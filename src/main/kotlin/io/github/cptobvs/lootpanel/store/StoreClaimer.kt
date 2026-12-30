package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.instance.ClaimSettings
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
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
import org.springframework.transaction.event.TransactionalEventListener
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpClientErrorException.TooManyRequests
import org.springframework.web.client.HttpClientErrorException.Unauthorized
import org.springframework.web.client.RestClientException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Claims for the games bots at the stores where that works without their browser, as long as they are on. */
@Component
class StoreClaimer(
    private val stores: List<OwnStore>,
    private val accounts: StoreRepository,
    private val cipher: SessionCipher,
    private val instances: InstanceRepository,
    private val updates: InstanceUpdates,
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
                // Read again before each turn: the owner may have stopped or changed the bot meanwhile.
                instances.findActive().forEach { bot ->
                    instances.findActive().find { it.id == bot.id }?.let(::checkAll)
                }
            } finally {
                isChecking.set(false)
            }
        }
    }

    /** Whoever starts a bot does not want to wait for the next round. */
    @TransactionalEventListener
    fun onStart(event: InstanceChanged) {
        val bot = event.instance
        if (bot.status == InstanceStatus.STARTING) applicationTaskExecutor.execute { checkAll(bot) }
    }

    private fun checkAll(bot: Instance) = stores.filter { it.store in bot.stores }.forEach { check(it, bot) }

    /** One account after the other, so that the stores get few requests. */
    @Synchronized
    fun check(store: OwnStore, bot: Instance) {
        val account = accounts.find(bot.id, store.store)?.takeIf { it.session != null } ?: return
        if (clock.instant() < (pausedUntil[store.store] ?: Instant.MIN)) return
        try {
            Round(store, bot, account).run()
        } catch (_: TooManyRequests) {
            logger.warn("{} wants fewer requests", store.store.logName)
            pausedUntil[store.store] = clock.instant() + PAUSE
        } catch (_: Unauthorized) {
            // The next round starts with new tokens.
            accounts.find(bot.id, store.store)?.let { accounts.expireTokens(it, clock.instant()) }
        } catch (e: StoreLoginEnded) {
            logger.info("{} has ended the login of bot {}: {}", store.store.logName, bot.id, e.message)
            endLogin(bot, account)
        } catch (e: RestClientException) {
            // Without the message, which may contain an answer about the account.
            val name = store.store.logName
            logger.warn("Could not check the account of bot {} at {}: {}", bot.id, name, e.javaClass.simpleName)
        }
        tellBeforeTheEnd(store, bot)
    }

    /** Whatever went wrong: the user can still claim it. */
    private fun tellBeforeTheEnd(store: OwnStore, bot: Instance) {
        // Whoever has to log in again knows that by now.
        val account = accounts.find(bot.id, store.store)?.takeIf { it.session != null } ?: return
        val offers = try {
            store.offersFor(account, bot.claimSettings ?: ClaimSettings())
        } catch (_: RestClientException) {
            return // The check has just logged it.
        }
        val done = accounts.findClaims(bot.id, account.store)
            .filter { it.state != GameState.OPEN || it.detail == ClaimDetail.NOT_FREE }.map(StoreClaim::offerId)
        val now = clock.instant()
        offers.filter { it.endsAt > now && it.endsAt <= now + LAST_CALL && it.id !in done }
            .forEach { leaveToUser(bot, account, it) }
    }

    /** Once per offer. Extras come along if possible, but nobody has to run after them. */
    private fun leaveToUser(bot: Instance, account: StoreAccount, offer: StoreOffer) {
        if (!offer.isExtra && accounts.addToldOffer(account, offer.id)) {
            tell(bot, ClaimItYourself(offer.title, account.store.logName))
        }
    }

    /** Null if the user has to log in again, or has just done so. */
    private fun currentSession(store: OwnStore, bot: Instance, account: StoreAccount): String? {
        val session = cipher.decrypt(account.store, bot.userId, account.session!!)
        if (session == null) {
            endLogin(bot, account)
            return null
        }
        if (clock.instant() < account.renewAt) return session
        val renewed = store.renew(session)
        // Saved before anything else can fail, because the old tokens may no longer work.
        val encrypted = cipher.encrypt(account.store, bot.userId, renewed.text)
        return renewed.text.takeIf { accounts.replaceSession(account, encrypted, renewed.renewAt) }
    }

    private fun endLogin(bot: Instance, account: StoreAccount) {
        // Not if the user has logged in again meanwhile.
        if (accounts.replaceSession(account, null, clock.instant())) {
            tell(bot, StoreLoginNeeded(account.store.logName))
            val _ = updates.publish(bot)
        }
    }

    private fun tell(bot: Instance, news: Notification) =
        events.publishEvent(UserNotification(bot.userId, news, bot.id))

    /** One look at one account. */
    private inner class Round(
        private val store: OwnStore,
        private val bot: Instance,
        private val account: StoreAccount,
    ) {
        private val name = account.store.logName

        fun run() {
            val now = clock.instant()
            // Renewed even if there is nothing to claim, otherwise the login would end.
            val session = currentSession(store, bot, account) ?: return
            val tries = accounts.findClaims(bot.id, account.store).associateBy(StoreClaim::offerId)
            val offers = store.offersFor(account, bot.claimSettings ?: ClaimSettings())
            val open = offers.filter { it.endsAt > now + MARGIN }.filter { offer ->
                val last = tries[offer.id]
                last == null || (last.state == GameState.OPEN && last.nextTryAt <= now)
            }
            val visit = store.visit(account, session)
            open.forEach { offer ->
                try {
                    claim(visit, offer, tries[offer.id])
                } catch (e: RestClientException) {
                    if (e is TooManyRequests || e is Unauthorized) throw e
                    // The other games shall not wait for this one.
                    logger.warn("Could not claim {} at {}: {}", offer.title, name, e.javaClass.simpleName)
                    // Without an entry before the first try, because it would count as claimed by LootPanel later.
                    tries[offer.id]?.let { save(offer, it.state, it.detail, it.onlyLook, SOON) }
                }
            }
        }

        private fun save(
            offer: StoreOffer,
            state: GameState,
            detail: String = "",
            onlyLook: Boolean = false,
            retry: Duration = RETRY,
        ) {
            val now = clock.instant()
            val claim = StoreClaim(offer.id, offer.title.take(MAX_TITLE), state, detail, onlyLook, now, now + retry)
            accounts.saveClaim(account, claim)
        }

        private fun claim(visit: StoreVisit, offer: StoreOffer, last: StoreClaim?) {
            when {
                visit.had(offer) -> return finish(offer, last)
                last?.onlyLook == true -> return save(offer, last.state, last.detail, onlyLook = true)
                !visit.isFree(offer) -> return save(offer, GameState.OPEN, ClaimDetail.NOT_FREE)
            }
            // Saved first: if the answer comes too late, the next round finds the game in the library.
            save(offer, GameState.OPEN, ClaimDetail.NO_ANSWER, retry = SOON)
            when (val answer = tryToClaim(visit, offer)) {
                ClaimAnswer.Accepted -> {
                    if (isThere(visit, offer)) {
                        save(offer, GameState.CLAIMED)
                        tell(bot, GamesClaimed(listOf(offer.title)))
                    } else {
                        save(offer, GameState.OPEN, ClaimDetail.UNCONFIRMED, onlyLook = true, retry = SOON)
                    }
                }

                ClaimAnswer.AlreadyOwned -> {
                    finish(offer, last)
                }

                is ClaimAnswer.Refused -> {
                    save(offer, GameState.OPEN, answer.detail, onlyLook = true)
                    leaveToUser(bot, account, offer)
                }
            }
        }

        private fun finish(offer: StoreOffer, last: StoreClaim?) {
            // Whoever has claimed it before LootPanel tried has done so without it.
            save(offer, if (last == null) GameState.OWNED else GameState.CLAIMED)
            if (last != null) tell(bot, GamesClaimed(listOf(offer.title)))
        }

        private fun tryToClaim(visit: StoreVisit, offer: StoreOffer): ClaimAnswer = try {
            visit.claim(offer)
        } catch (e: HttpClientErrorException) {
            if (e is TooManyRequests || e is Unauthorized) throw e
            logger.info("{} refuses {} with status {}", name, offer.title, e.statusCode.value())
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
    }

    private companion object {
        const val INTERVAL = "\${app.bots.store-interval}"
        const val MAX_TITLE = 200

        /** Not in the last minutes, when it might already cost something. */
        val MARGIN: Duration = Duration.ofMinutes(10)

        /** Some offers only last a day, and a single failed try is no reason to tell. */
        val LAST_CALL: Duration = Duration.ofHours(12)
        val PAUSE: Duration = Duration.ofHours(1)
        val SOON: Duration = Duration.ofHours(1)
        val RETRY: Duration = Duration.ofHours(6)
        const val LOOKS = 3
        val LOOK_AGAIN: Duration = Duration.ofSeconds(2)
    }
}
