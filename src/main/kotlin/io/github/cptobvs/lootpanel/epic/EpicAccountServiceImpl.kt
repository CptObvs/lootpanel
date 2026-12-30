package io.github.cptobvs.lootpanel.epic

import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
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
class EpicAccountServiceImpl(
    private val accounts: EpicRepository,
    private val client: EpicClient,
    private val claimer: EpicClaimer,
    private val cipher: EpicSessionCipher,
    private val transactions: TransactionTemplate,
    private val applicationTaskExecutor: AsyncTaskExecutor,
    private val clock: Clock,
) : EpicAccountService {
    private val logger = LoggerFactory.getLogger(javaClass)

    private class Attempt(val startedAt: Instant) {
        val state = randomText(STATE_BYTES)
        val verifier = randomText(VERIFIER_BYTES)
        val key = LoginKey()
    }

    private val checks = SlidingWindow(CHECK_WINDOW, MAX_CHECKS, clock)

    /** The latest of each user. */
    private val attempts = ConcurrentHashMap<String, Attempt>()

    override fun account(userId: String): EpicAccountResponse {
        val account = accounts.find(userId)
        return EpicAccountResponse(
            name = account?.displayName,
            signedIn = account?.session != null,
            lastCheckedAt = account?.lastCheckedAt,
            games = accounts.findGames(userId),
        )
    }

    override fun startLogin(userId: String): EpicLoginResponse {
        val attempt = Attempt(clock.instant())
        attempts[userId] = attempt
        return EpicLoginResponse(client.loginUrl(attempt.state, attempt.verifier))
    }

    override fun finishLogin(userId: String, address: String): EpicAccountResponse {
        val attempt = attempts[userId]?.takeIf { clock.instant() < it.startedAt + VALID }
            ?: throw ConflictException("Open the login of Epic again")
        val code = codeOf(address.trim(), attempt.state)
        // Epic accepts a code only once.
        if (!attempts.remove(userId, attempt)) throw ConflictException("Open the login of Epic again")
        val account = try {
            val tokens = client.login(code, attempt.verifier, attempt.key)
            val profile = client.profile(tokens.accountId, tokens.session)
            EpicAccount(
                userId = userId,
                epicId = tokens.accountId,
                displayName = profile.displayName,
                country = profile.country,
                session = cipher.encrypt(userId, tokens.session),
                renewAt = tokens.renewAt,
                lastCheckedAt = null,
            )
        } catch (e: EpicLoginEnded) {
            logger.info("Epic has refused a login: {}", e.message)
            throw BadGatewayException("Epic has refused the login")
        } catch (e: RestClientException) {
            logger.warn("Could not log in to Epic: {}", e.javaClass.simpleName)
            throw BadGatewayException("Epic does not answer")
        }
        if (accounts.isTaken(account.epicId, userId)) throw ConflictException("Somebody else uses this Epic account")
        transactions.executeWithoutResult { accounts.save(account) }
        applicationTaskExecutor.execute { claimer.check(userId) }
        return account(userId)
    }

    /** The address comes from the user, so nothing ever opens it. */
    private fun codeOf(address: String, state: String): String {
        val parts = try {
            UriComponentsBuilder.fromUriString(address).build()
        } catch (_: IllegalArgumentException) {
            null
        }
        val query = parts?.queryParams
        if (parts == null || !address.startsWith(EpicClient.REDIRECT) || query?.getFirst("state") != state) {
            throw BadRequestException("This is not the address from the login of Epic")
        }
        return query.getFirst("code") ?: throw BadRequestException("This is not the address from the login of Epic")
    }

    override fun check(userId: String) {
        if (checks.add(userId) > MAX_CHECKS) throw TooManyRequestsException("Wait a few minutes")
        applicationTaskExecutor.execute { claimer.check(userId, isWanted = true) }
    }

    override fun disconnect(userId: String) {
        val session = accounts.find(userId)?.session?.let { cipher.decrypt(userId, it) }
        accounts.delete(userId)
        try {
            session?.let(client::logOut)
        } catch (e: RestClientException) {
            // It ends by itself after a while.
            logger.info("Epic did not end the login: {}", e.javaClass.simpleName)
        }
    }

    private companion object {
        const val STATE_BYTES = 24
        const val VERIFIER_BYTES = 48
        const val MAX_CHECKS = 3
        val CHECK_WINDOW: Duration = Duration.ofMinutes(15)
        val VALID: Duration = Duration.ofMinutes(15)
    }
}
