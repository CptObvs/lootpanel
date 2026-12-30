package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.ForbiddenException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceLifecycle
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.results.FreeGame
import io.github.cptobvs.lootpanel.results.GameState
import io.github.cptobvs.lootpanel.user.CurrentUser
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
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
    private val browserStores: BrowserStores,
    private val claimer: StoreClaimer,
    private val cipher: SessionCipher,
    private val bots: InstanceService,
    private val instances: InstanceRepository,
    private val lifecycle: InstanceLifecycle,
    private val events: ApplicationEventPublisher,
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

    /** By user, because bots are quickly created. */
    private val starts = SlidingWindow(START_WINDOW, MAX_STARTS, clock)

    /** The latest of each bot and store. */
    private val attempts = ConcurrentHashMap<String, Attempt>()

    private fun find(store: String) =
        stores.find { it.store.value == store } ?: throw NotFoundException("Unknown store")

    private fun key(bot: Instance, store: OwnStore) = "${bot.id} ${store.store}"

    /** Also admins cannot log in others. */
    private fun requireOwn(botId: String, user: CurrentUser): Instance = bots.require(botId, user).also {
        if (it.userId != user.id) throw ForbiddenException("Only the owner can log in the bot")
    }

    override fun startLogin(botId: String, user: CurrentUser, store: String): StoreLoginResponse {
        val target = find(store)
        val bot = requireOwn(botId, user)
        if (target.store !in bot.stores) throw BadRequestException("store: is not selected for this bot")
        if (starts.add("${user.id} ${target.store}") > MAX_STARTS) throw TooManyRequestsException("Wait a few minutes")
        val login = try {
            target.startLogin()
        } catch (e: RestClientException) {
            logger.warn("{} does not start a login: {}", target.store.logName, e.javaClass.simpleName)
            throw BadGatewayException("The store does not answer")
        }
        attempts[key(bot, target)] = Attempt(login, clock.instant())
        return StoreLoginResponse(login.url, target.redirect.takeIf { login is AddressLogin })
    }

    private fun attempt(bot: Instance, store: OwnStore) =
        attempts[key(bot, store)]?.takeIf { clock.instant() < it.startedAt + VALID }
            ?: throw ConflictException("Open the login again")

    override fun finishLogin(botId: String, user: CurrentUser, store: String, address: String) {
        val target = find(store)
        val bot = requireOwn(botId, user)
        val attempt = attempt(bot, target)
        val pending = attempt.login as? AddressLogin ?: throw ConflictException("Open the login again")
        val code = codeOf(address.trim(), target.redirect, pending.state)
        // Stores accept a code only once.
        if (!attempts.remove(key(bot, target), attempt)) throw ConflictException("Open the login again")
        val login = try {
            pending.finish(code)
        } catch (e: StoreLoginEnded) {
            throw refused(target, e)
        } catch (e: RestClientException) {
            // Without the message, which may contain an answer about the account.
            logger.warn("Could not log in to {}: {}", target.store.logName, e.javaClass.simpleName)
            throw BadGatewayException("The store does not answer")
        }
        connect(bot, target, login)
    }

    private fun refused(store: OwnStore, e: StoreLoginEnded): BadGatewayException {
        logger.info("{} has refused a login: {}", store.store.logName, e.message)
        return BadGatewayException(e.hint ?: "The store has refused the login")
    }

    override fun checkLogin(botId: String, user: CurrentUser, store: String): StoreLoginState {
        val target = find(store)
        val bot = requireOwn(botId, user)
        val attempt = attempt(bot, target)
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
                attempts.remove(key(bot, target), attempt)
                throw refused(target, e)
            } catch (e: RestClientException) {
                logger.warn("{} does not tell about a login: {}", target.store.logName, e.javaClass.simpleName)
                null
            } ?: return StoreLoginState(connected = false)
            // Not if the user has started another one meanwhile.
            if (attempts[key(bot, target)] !== attempt) throw ConflictException("Open the login again")
            connect(bot, target, login)
            attempt.isConnected = true
        }
        return StoreLoginState(connected = true)
    }

    private fun connect(bot: Instance, target: OwnStore, login: StoreLogin) {
        if (accounts.isTaken(target.store, login.accountId, bot.id)) {
            throw ConflictException("Another bot already uses this account")
        }
        val usedBrowser = target.store in browserStores[bot]
        val account = StoreAccount(
            botId = bot.id,
            store = target.store,
            accountId = login.accountId,
            displayName = login.name,
            country = login.country,
            session = cipher.encrypt(target.store, bot.userId, login.session.text),
            renewAt = login.session.renewAt,
        )
        val current = change(bot) {
            // Its browser no longer goes there, not even after "disconnect".
            it.signedInStores -= target.store
            accounts.save(account)
        }
        val isRunning = current.status == InstanceStatus.RUNNING
        val isOutdated = usedBrowser || current.restartRequired
        if (isRunning && isOutdated && current.loginStore == null && restart(bot)) return
        // A bot that is off does not claim anything, and one that starts looks by itself.
        if (isRunning) applicationTaskExecutor.execute { claimer.check(target, current) }
    }

    /** Otherwise its browser would still try the same. */
    private fun restart(bot: Instance): Boolean = try {
        val _ = lifecycle.restart(bot.id)
        true
    } catch (_: ConflictException) {
        false // Its owner was faster.
    }

    /** Also tells the web app. */
    private fun change(bot: Instance, action: (Instance) -> Unit): Instance = transactions.execute {
        val current = instances.findLockedById(bot.id) ?: throw NotFoundException("Instance not found")
        action(current)
        events.publishEvent(InstanceChanged(current))
        current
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

    override fun disconnect(botId: String, user: CurrentUser, store: String) {
        val target = find(store)
        val bot = requireOwn(botId, user)
        val session = accounts.find(bot.id, target.store)?.session
            ?.let { cipher.decrypt(target.store, bot.userId, it) }
        val _ = change(bot) { accounts.delete(bot.id, target.store) }
        try {
            session?.let(target::logOut)
        } catch (e: RestClientException) {
            // It ends by itself after a while.
            logger.info("{} did not end the login: {}", target.store.logName, e.javaClass.simpleName)
        }
    }

    override fun games(botId: String): List<FreeGame> {
        val games = accounts.findGames(botId)
        val urls = games.filter { it.state == GameState.OPEN }.map(FreeGame::store).distinct()
            .associateWith { store -> stores.find { it.store == store }?.let(::claimUrls).orEmpty() }
        return games.map { if (it.state == GameState.OPEN) it.copy(url = urls[it.store]?.get(it.title)) else it }
    }

    private fun claimUrls(store: OwnStore): Map<String, String> = try {
        store.claimUrls()
    } catch (e: RestClientException) {
        logger.warn("{} does not tell what is free: {}", store.store.logName, e.message)
        emptyMap()
    }

    private companion object {
        const val MAX_STARTS = 10
        val START_WINDOW: Duration = Duration.ofMinutes(15)
        val VALID: Duration = Duration.ofMinutes(15)

        /** Epic wants it that way. */
        val ASK_PAUSE: Duration = Duration.ofSeconds(10)
    }
}
