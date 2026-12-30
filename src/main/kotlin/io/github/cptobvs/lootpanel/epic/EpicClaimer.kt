package io.github.cptobvs.lootpanel.epic

import io.github.cptobvs.lootpanel.notification.EpicLoginNeeded
import io.github.cptobvs.lootpanel.notification.EpicNeedsUser
import io.github.cptobvs.lootpanel.notification.GamesClaimed
import io.github.cptobvs.lootpanel.notification.Notification
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.results.GameState
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.core.task.AsyncTaskExecutor
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpClientErrorException.TooManyRequests
import org.springframework.web.client.HttpClientErrorException.Unauthorized
import org.springframework.web.client.RestClientException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

/** Claims what Epic gives away for everyone who has connected their account, without a browser. */
@Component
class EpicClaimer(
    private val offers: EpicOffers,
    private val client: EpicClient,
    private val accounts: EpicRepository,
    private val cipher: EpicSessionCipher,
    private val events: ApplicationEventPublisher,
    private val applicationTaskExecutor: AsyncTaskExecutor,
    private val clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val isChecking = AtomicBoolean()
    private var pausedUntil: Instant = Instant.MIN

    /** In the background, because the monitoring of the bots shares the thread of the schedule. */
    @Scheduled(initialDelayString = INTERVAL, fixedDelayString = INTERVAL)
    fun checkAll() {
        if (!isChecking.compareAndSet(false, true)) return
        applicationTaskExecutor.execute {
            try {
                val active = accounts.findActive()
                val free = if (active.isEmpty()) emptyList() else freeGames()
                active.forEach { check(it.userId, free = free) }
            } finally {
                isChecking.set(false)
            }
        }
    }

    /** Empty if Epic does not tell. The logins are renewed anyway. */
    private fun freeGames() = try {
        offers.claimable()
    } catch (e: RestClientException) {
        logger.warn("Could not ask Epic for its free games: {}", e.message)
        emptyList()
    }

    /**
     * One account after the other, so that Epic gets few requests.
     *
     * @param isWanted the user asks for it, so also try again what Epic has refused
     */
    @Synchronized
    fun check(userId: String, isWanted: Boolean = false, free: List<Pair<EpicOffers.Offer, Instant>> = freeGames()) {
        val account = accounts.find(userId)?.takeIf { it.session != null } ?: return
        if (clock.instant() < pausedUntil) return
        try {
            claimAll(account, isWanted, free)
        } catch (_: TooManyRequests) {
            logger.warn("Epic wants fewer requests")
            pausedUntil = clock.instant() + PAUSE
        } catch (_: Unauthorized) {
            // The next round starts with new tokens.
            accounts.find(userId)?.let { accounts.expireTokens(it, clock.instant()) }
        } catch (e: EpicLoginEnded) {
            logger.info("Epic has ended the login of user {}: {}", userId, e.message)
            endLogin(account)
        } catch (e: RestClientException) {
            // Without the message, which may contain an answer about the account.
            logger.warn("Could not check the Epic account of user {}: {}", userId, e.javaClass.simpleName)
        }
    }

    private fun claimAll(account: EpicAccount, isWanted: Boolean, free: List<Pair<EpicOffers.Offer, Instant>>) {
        val now = clock.instant()
        val tries = accounts.findClaims(account.userId).associateBy(EpicClaim::offerId)
        val open = free.filter { (_, end) -> end > now + MARGIN }.map { it.first }.filter { offer ->
            val last = tries[offer.id]
            last == null || (last.state == GameState.OPEN && (isWanted || last.nextTryAt <= now))
        }
        // Renewed even if there is nothing to claim, otherwise the login would end.
        val session = currentSession(account, now) ?: return
        if (open.isNotEmpty()) {
            val library = client.library(account.epicId, session)
            open.forEach { offer ->
                try {
                    claim(account, session, offer, tries[offer.id], library, isWanted)
                } catch (e: RestClientException) {
                    if (e is TooManyRequests || e is Unauthorized) throw e
                    // The other games shall not wait for this one.
                    logger.warn("Could not claim {} at Epic: {}", offer.title, e.javaClass.simpleName)
                    save(account, offer, GameState.OPEN, NO_ANSWER, tries[offer.id]?.onlyLook == true, SOON)
                }
            }
        }
        accounts.markAsChecked(account.userId, clock.instant())
    }

    /** Null if the user has to log in again, or has just done so. */
    private fun currentSession(account: EpicAccount, now: Instant): EpicSession? {
        val session = cipher.decrypt(account.userId, account.session!!)
        if (session == null) {
            endLogin(account)
            return null
        }
        if (now < account.renewAt) return session
        val tokens = client.renew(session)
        // Saved before anything else can fail, because the old tokens no longer work.
        val isSaved = accounts.replaceSession(account, cipher.encrypt(account.userId, tokens.session), tokens.renewAt)
        return tokens.session.takeIf { isSaved }
    }

    private fun endLogin(account: EpicAccount) {
        // Not if the user has logged in again meanwhile.
        if (accounts.replaceSession(account, null, clock.instant())) tell(account, EpicLoginNeeded)
    }

    private fun save(
        account: EpicAccount,
        offer: EpicOffers.Offer,
        state: GameState,
        detail: String,
        onlyLook: Boolean,
        retry: Duration,
    ) {
        val now = clock.instant()
        val claim = EpicClaim(offer.id, offer.title.take(MAX_TITLE), state, detail, onlyLook, now, now + retry)
        accounts.saveClaim(account, claim)
    }

    private fun claim(
        account: EpicAccount,
        session: EpicSession,
        offer: EpicOffers.Offer,
        last: EpicClaim?,
        library: Set<EpicItem>,
        isWanted: Boolean,
    ) {
        fun save(state: GameState, detail: String = "", onlyLook: Boolean = false, retry: Duration = RETRY) =
            save(account, offer, state, detail, onlyLook, retry)

        fun finish() {
            // Whoever has claimed it before LootPanel tried has done so without it.
            save(if (last == null) GameState.OWNED else GameState.CLAIMED)
            if (last != null) tell(account, GamesClaimed(listOf(offer.title)))
        }

        val details = client.details(offer, account.country)
        val wanted = details.items + EpicItem(offer.namespace, offer.id)
        when {
            wanted.any(library::contains) -> return finish()
            last?.onlyLook == true && !isWanted -> return save(last.state, last.detail, onlyLook = true)
            !details.isFree -> return save(GameState.OPEN, NOT_FREE)
        }
        // Saved first: if the answer comes too late, the next round finds the game in the library.
        save(GameState.OPEN, NO_ANSWER, retry = SOON)
        when (val answer = tryToClaim(account, session, offer)) {
            "SUCCESS" -> {
                if (isInLibrary(account, session, wanted)) {
                    save(GameState.CLAIMED)
                    tell(account, GamesClaimed(listOf(offer.title)))
                } else {
                    save(GameState.OPEN, UNCONFIRMED, onlyLook = true, retry = SOON)
                }
            }

            "REACHED_PURCHASE_LIMIT" -> {
                finish()
            }

            else -> {
                logger.info("Epic answers {} for {}", answer.filter { it.isLetter() || it == '_' }, offer.title)
                save(GameState.OPEN, REASONS[answer] ?: BLOCKED, onlyLook = true)
                if (last?.onlyLook != true) tell(account, EpicNeedsUser(offer.title))
            }
        }
    }

    /** Empty if Epic refuses it without saying why. */
    private fun tryToClaim(account: EpicAccount, session: EpicSession, offer: EpicOffers.Offer): String = try {
        client.claim(account.epicId, session, offer)
    } catch (e: HttpClientErrorException) {
        if (e is TooManyRequests || e is Unauthorized) throw e
        logger.info("Epic refuses {} with status {}", offer.title, e.statusCode.value())
        ""
    }

    /** It takes Epic a moment. */
    private fun isInLibrary(account: EpicAccount, session: EpicSession, wanted: List<EpicItem>): Boolean {
        repeat(LOOKS) { look ->
            if (look > 0) Thread.sleep(LOOK_AGAIN)
            if (client.library(account.epicId, session).any(wanted::contains)) return true
        }
        return false
    }

    private fun tell(account: EpicAccount, news: Notification) =
        events.publishEvent(UserNotification(account.userId, news, instanceId = null))

    private companion object {
        const val INTERVAL = "\${app.bots.epic-interval}"
        const val MAX_TITLE = 200

        /** Not in the last minutes, when it might already cost something. */
        val MARGIN: Duration = Duration.ofMinutes(10)
        val PAUSE: Duration = Duration.ofHours(1)
        val SOON: Duration = Duration.ofHours(1)
        val RETRY: Duration = Duration.ofHours(6)
        const val LOOKS = 3
        val LOOK_AGAIN: Duration = Duration.ofSeconds(2)

        /** The web app translates them, as those of the Games Claimer. */
        const val NO_ANSWER = "no answer"
        const val UNCONFIRMED = "unconfirmed"
        const val NOT_FREE = "not free"
        const val BLOCKED = "blocked"
        val REASONS = mapOf("CAPTCHA_VERIFY_FAILED" to "challenge", "CHECKOUT" to "checkout")
    }
}
