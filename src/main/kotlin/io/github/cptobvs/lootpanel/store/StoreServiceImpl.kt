package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.results.FreeGame
import org.slf4j.LoggerFactory
import org.springframework.core.task.AsyncTaskExecutor
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.RestClientException
import org.springframework.web.util.UriComponentsBuilder
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

@Service
class StoreServiceImpl(
    private val stores: List<OwnStore>,
    private val accounts: StoreRepository,
    private val claimer: StoreClaimer,
    private val cipher: SessionCipher,
    private val transactions: TransactionTemplate,
    private val applicationTaskExecutor: AsyncTaskExecutor,
    private val clock: Clock,
) : StoreService {
    private val logger = LoggerFactory.getLogger(javaClass)

    private class Attempt(val login: PendingLogin, val startedAt: Instant) {
        /** When the store may be asked again. */
        var askAt: Instant = Instant.MIN
        var isConnected = false
    }

    private val checks = SlidingWindow(CHECK_WINDOW, MAX_CHECKS, clock)
    private val starts = SlidingWindow(CHECK_WINDOW, MAX_STARTS, clock)

    /** The latest of each user and store. */
    private val attempts = ConcurrentHashMap<String, Attempt>()

    private fun find(store: String) =
        stores.find { it.store.value == store } ?: throw NotFoundException("Unknown store")

    private fun key(userId: String, store: OwnStore) = "$userId ${store.store}"

    override fun all(userId: String): List<StoreResponse> {
        val games = accounts.findGames(userId)
        return stores.sortedBy(OwnStore::store).map { store ->
            StoreResponse(store.store, offers(store), account(userId, store, games))
        }
    }

    private fun account(userId: String, store: OwnStore, games: List<FreeGame>) =
        accounts.find(userId, store.store)?.let { account ->
            StoreAccountResponse(
                name = account.displayName,
                signedIn = account.session != null,
                lastCheckedAt = account.lastCheckedAt,
                options = account.options,
                games = games.filter { it.store == store.store },
            )
        }

    private fun offers(store: OwnStore): StoreOffers? = try {
        store.offers()
    } catch (e: RestClientException) {
        logger.warn("{} does not tell what is free: {}", store.store.logName, e.message)
        null
    }

    override fun startLogin(userId: String, store: String): StoreLoginResponse {
        val target = find(store)
        if (starts.add(key(userId, target)) > MAX_STARTS) throw TooManyRequestsException("Wait a few minutes")
        val login = target.startLogin()
        attempts[key(userId, target)] = Attempt(login, clock.instant())
        return StoreLoginResponse(login.url, target.redirect.takeIf { login is AddressLogin })
    }

    private fun attempt(userId: String, store: OwnStore) =
        attempts[key(userId, store)]?.takeIf { clock.instant() < it.startedAt + VALID }
            ?: throw ConflictException("Open the login again")

    override fun finishLogin(userId: String, store: String, address: String) {
        val target = find(store)
        val attempt = attempt(userId, target)
        val pending = attempt.login as? AddressLogin ?: throw ConflictException("Open the login again")
        val code = codeOf(address.trim(), target.redirect, pending.state)
        // Stores accept a code only once.
        if (!attempts.remove(key(userId, target), attempt)) throw ConflictException("Open the login again")
        val login = try {
            pending.finish(code)
        } catch (e: StoreLoginEnded) {
            throw refused(target, e)
        } catch (e: RestClientException) {
            // Without the message, which may contain an answer about the account.
            logger.warn("Could not log in to {}: {}", target.store.logName, e.javaClass.simpleName)
            throw BadGatewayException("The store does not answer")
        }
        connect(userId, target, login)
    }

    private fun refused(store: OwnStore, e: StoreLoginEnded): BadGatewayException {
        logger.info("{} has refused a login: {}", store.store.logName, e.message)
        return BadGatewayException("The store has refused the login")
    }

    override fun checkLogin(userId: String, store: String): StoreLoginState {
        val target = find(store)
        val attempt = attempt(userId, target)
        val pending = attempt.login as? ConfirmedLogin ?: throw ConflictException("Open the login again")
        // Several tabs may ask, and an answer may get lost, but the store tells it only once.
        synchronized(attempt) {
            if (attempt.isConnected) return StoreLoginState(connected = true)
            val now = clock.instant()
            if (now < attempt.askAt) return StoreLoginState(connected = false)
            attempt.askAt = now + ASK_PAUSE
            val login = try {
                pending.ask()
            } catch (e: StoreLoginEnded) {
                attempts.remove(key(userId, target), attempt)
                throw refused(target, e)
            } catch (e: RestClientException) {
                logger.warn("{} does not tell about a login: {}", target.store.logName, e.javaClass.simpleName)
                null
            } ?: return StoreLoginState(connected = false)
            // Not if the user has started another one meanwhile.
            if (attempts[key(userId, target)] !== attempt) throw ConflictException("Open the login again")
            connect(userId, target, login)
            attempt.isConnected = true
        }
        return StoreLoginState(connected = true)
    }

    private fun connect(userId: String, target: OwnStore, login: StoreLogin) {
        if (accounts.isTaken(target.store, login.accountId, userId)) {
            throw ConflictException("Somebody else uses this account")
        }
        val account = StoreAccount(
            userId = userId,
            store = target.store,
            accountId = login.accountId,
            displayName = login.name,
            country = login.country,
            session = cipher.encrypt(target.store, userId, login.session.text),
            renewAt = login.session.renewAt,
            lastCheckedAt = null,
            options = accounts.find(userId, target.store)?.options ?: StoreOptions(mobile = false, discounts = false),
        )
        transactions.executeWithoutResult { accounts.save(account) }
        applicationTaskExecutor.execute { claimer.check(target, userId) }
    }

    /** The address comes from the user, so nothing ever opens it. */
    private fun codeOf(address: String, redirect: String, state: String?): String {
        val query = try {
            UriComponentsBuilder.fromUriString(address).build().queryParams
        } catch (_: IllegalArgumentException) {
            null
        }
        val isRight = address.substringBefore('?') == redirect.substringBefore('?') &&
            (state == null || query?.getFirst("state") == state)
        return query?.getFirst("code")?.takeIf { isRight }
            ?: throw BadRequestException("This is not the address from the login")
    }

    override fun setOptions(userId: String, store: String, options: StoreOptions) {
        val target = find(store)
        if (!accounts.setOptions(userId, target.store, options)) throw NotFoundException("No account is connected")
        applicationTaskExecutor.execute { claimer.check(target, userId) }
    }

    override fun check(userId: String, store: String) {
        val target = find(store)
        if (checks.add(key(userId, target)) > MAX_CHECKS) throw TooManyRequestsException("Wait a few minutes")
        applicationTaskExecutor.execute { claimer.check(target, userId, isWanted = true) }
    }

    override fun disconnect(userId: String, store: String) {
        val target = find(store)
        val session = accounts.find(userId, target.store)?.session?.let { cipher.decrypt(target.store, userId, it) }
        accounts.delete(userId, target.store)
        try {
            session?.let(target::logOut)
        } catch (e: RestClientException) {
            // It ends by itself after a while.
            logger.info("{} did not end the login: {}", target.store.logName, e.javaClass.simpleName)
        }
    }

    private companion object {
        const val MAX_CHECKS = 3
        const val MAX_STARTS = 10
        val CHECK_WINDOW: Duration = Duration.ofMinutes(15)
        val VALID: Duration = Duration.ofMinutes(15)

        /** Epic wants it that way. */
        val ASK_PAUSE: Duration = Duration.ofSeconds(10)
    }
}
