package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.notification.ClaimItYourself
import io.github.cptobvs.lootpanel.notification.GamesClaimed
import io.github.cptobvs.lootpanel.notification.Notification
import io.github.cptobvs.lootpanel.notification.StoreLoginNeeded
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Claims what the stores give away for everyone who has connected an account, without a browser. */
@Component
class StoreClaimer(
    private val stores: List<OwnStore>,
    private val accounts: StoreRepository,
    private val cipher: SessionCipher,
    private val events: ApplicationEventPublisher,
    private val applicationTaskExecutor: AsyncTaskExecutor,
    private val clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val isChecking = AtomicBoolean()
    private val pausedUntil = ConcurrentHashMap<GameStore, Instant>()

    /** In the background, because the monitoring of the bots shares the thread of the schedule. */
    @Scheduled(initialDelayString = INTERVAL, fixedDelayString = INTERVAL)
    fun checkAll() {
        if (!isChecking.compareAndSet(false, true)) return
        applicationTaskExecutor.execute {
            try {
                accounts.findActive().forEach { account ->
                    stores.find { it.store == account.store }?.let { check(it, account.userId) }
                }
            } finally {
                isChecking.set(false)
            }
        }
    }

    /**
     * One account after the other, so that the stores get few requests.
     *
     * @param isWanted the user asks for it, so also try again what the store has refused
     */
    @Synchronized
    fun check(store: OwnStore, userId: String, isWanted: Boolean = false) {
        val account = accounts.find(userId, store.store)?.takeIf { it.session != null } ?: return
        if (clock.instant() < (pausedUntil[store.store] ?: Instant.MIN)) return
        try {
            claimAll(store, account, isWanted)
        } catch (_: TooManyRequests) {
            logger.warn("{} wants fewer requests", store.store.logName)
            pausedUntil[store.store] = clock.instant() + PAUSE
        } catch (_: Unauthorized) {
            // The next round starts with new tokens.
            accounts.find(userId, store.store)?.let { accounts.expireTokens(it, clock.instant()) }
        } catch (e: StoreLoginEnded) {
            logger.info("{} has ended the login of user {}: {}", store.store.logName, userId, e.message)
            endLogin(account)
        } catch (e: RestClientException) {
            // Without the message, which may contain an answer about the account.
            val name = store.store.logName
            logger.warn("Could not check the account of user {} at {}: {}", userId, name, e.javaClass.simpleName)
        }
    }

    private fun claimAll(store: OwnStore, account: StoreAccount, isWanted: Boolean) {
        val now = clock.instant()
        // Renewed even if there is nothing to claim, otherwise the login would end.
        val session = currentSession(store, account, now) ?: return
        val tries = accounts.findClaims(account.userId, account.store).associateBy(StoreClaim::offerId)
        val open = store.offersFor(account).filter { it.endsAt > now + MARGIN }.filter { offer ->
            val last = tries[offer.id]
            last == null || (last.state == GameState.OPEN && (isWanted || last.nextTryAt <= now))
        }
        val visit = store.visit(account, session)
        open.forEach { offer ->
            try {
                claim(account, visit, offer, tries[offer.id], isWanted)
            } catch (e: RestClientException) {
                if (e is TooManyRequests || e is Unauthorized) throw e
                // The other games shall not wait for this one.
                logger.warn("Could not claim {} at {}: {}", offer.title, account.store.logName, e.javaClass.simpleName)
                // Without an entry before the first try, because it would count as claimed by LootPanel later.
                tries[offer.id]?.let { save(account, offer, it.state, it.detail, it.onlyLook, SOON) }
            }
        }
        accounts.markAsChecked(account, clock.instant())
    }

    /** Null if the user has to log in again, or has just done so. */
    private fun currentSession(store: OwnStore, account: StoreAccount, now: Instant): String? {
        val session = cipher.decrypt(account.store, account.userId, account.session!!)
        if (session == null) {
            endLogin(account)
            return null
        }
        if (now < account.renewAt) return session
        val renewed = store.renew(session)
        // Saved before anything else can fail, because the old tokens may no longer work.
        val encrypted = cipher.encrypt(account.store, account.userId, renewed.text)
        return renewed.text.takeIf { accounts.replaceSession(account, encrypted, renewed.renewAt) }
    }

    private fun endLogin(account: StoreAccount) {
        // Not if the user has logged in again meanwhile.
        if (accounts.replaceSession(account, null, clock.instant())) {
            tell(account, StoreLoginNeeded(account.store.logName))
        }
    }

    private fun save(
        account: StoreAccount,
        offer: StoreOffer,
        state: GameState,
        detail: String,
        onlyLook: Boolean,
        retry: Duration,
    ) {
        val now = clock.instant()
        val claim = StoreClaim(offer.id, offer.title.take(MAX_TITLE), state, detail, onlyLook, now, now + retry)
        accounts.saveClaim(account, claim)
    }

    private fun claim(
        account: StoreAccount,
        visit: StoreVisit,
        offer: StoreOffer,
        last: StoreClaim?,
        isWanted: Boolean,
    ) {
        fun save(state: GameState, detail: String = "", onlyLook: Boolean = false, retry: Duration = RETRY) =
            save(account, offer, state, detail, onlyLook, retry)

        fun finish() {
            // Whoever has claimed it before LootPanel tried has done so without it.
            save(if (last == null) GameState.OWNED else GameState.CLAIMED)
            if (last != null) tell(account, GamesClaimed(listOf(offer.title)))
        }

        when {
            visit.had(offer) -> return finish()
            last?.onlyLook == true && !isWanted -> return save(last.state, last.detail, onlyLook = true)
            !visit.isFree(offer) -> return save(GameState.OPEN, ClaimDetail.NOT_FREE)
        }
        // Saved first: if the answer comes too late, the next round finds the game in the library.
        save(GameState.OPEN, ClaimDetail.NO_ANSWER, retry = SOON)
        when (val answer = tryToClaim(account, visit, offer)) {
            ClaimAnswer.Accepted -> {
                if (isThere(visit, offer)) {
                    save(GameState.CLAIMED)
                    tell(account, GamesClaimed(listOf(offer.title)))
                } else {
                    save(GameState.OPEN, ClaimDetail.UNCONFIRMED, onlyLook = true, retry = SOON)
                }
            }

            ClaimAnswer.AlreadyOwned -> {
                finish()
            }

            is ClaimAnswer.Refused -> {
                save(GameState.OPEN, answer.detail, onlyLook = true)
                // Extras come along if possible. Nobody has to run after them.
                if (last?.onlyLook != true && !offer.isExtra) {
                    tell(account, ClaimItYourself(offer.title, account.store.logName))
                }
            }
        }
    }

    private fun tryToClaim(account: StoreAccount, visit: StoreVisit, offer: StoreOffer): ClaimAnswer = try {
        visit.claim(offer)
    } catch (e: HttpClientErrorException) {
        if (e is TooManyRequests || e is Unauthorized) throw e
        logger.info("{} refuses {} with status {}", account.store.logName, offer.title, e.statusCode.value())
        ClaimAnswer.Refused(ClaimDetail.BLOCKED)
    }

    /** It takes the stores a moment. */
    private fun isThere(visit: StoreVisit, offer: StoreOffer): Boolean {
        repeat(LOOKS) { look ->
            if (look > 0) Thread.sleep(LOOK_AGAIN)
            if (visit.has(offer)) return true
        }
        return false
    }

    private fun tell(account: StoreAccount, news: Notification) =
        events.publishEvent(UserNotification(account.userId, news, instanceId = null))

    private companion object {
        const val INTERVAL = "\${app.bots.store-interval}"
        const val MAX_TITLE = 200

        /** Not in the last minutes, when it might already cost something. */
        val MARGIN: Duration = Duration.ofMinutes(10)
        val PAUSE: Duration = Duration.ofHours(1)
        val SOON: Duration = Duration.ofHours(1)
        val RETRY: Duration = Duration.ofHours(6)
        const val LOOKS = 3
        val LOOK_AGAIN: Duration = Duration.ofSeconds(2)
    }
}
