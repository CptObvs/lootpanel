package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.console.ConsoleService
import io.github.cptobvs.lootpanel.instance.FinishedRuns
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceLifecycle
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.instance.LoginState
import io.github.cptobvs.lootpanel.instance.StoreLogin
import io.github.cptobvs.lootpanel.instance.StoreLogins
import io.github.cptobvs.lootpanel.notification.StoreNeedsUser
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.store.BrowserStores
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Duration

/** Finds out which store waits for a login, so that the web app can guide the user. */
@Component
class StoreLoginWatcher(
    private val console: ConsoleService,
    private val logins: StoreLogins,
    private val finishedRuns: FinishedRuns,
    private val browserStores: BrowserStores,
    private val instances: InstanceRepository,
    private val lifecycle: InstanceLifecycle,
    private val bots: Bots,
    private val clock: Clock,
    private val events: ApplicationEventPublisher,
    private val transaction: TransactionTemplate,
) : InstanceWatcher {
    override val types = setOf(BotType.GAMES)

    override fun check(instance: Instance) {
        if (instance.loginStore != null) return endForgottenLogin(instance)
        val lines = console.recentLines(instance, RECENT_LINES)
        finishedRuns.update(instance, StoreLogins.isFinished(lines).takeIf { it })
        val found = StoreLogins.find(lines, browserStores[instance])
        val known = logins[instance].let { it.thatNeedUser() + it.storesIn(LoginState.MISSED) }
        if (!logins.update(instance, found)) return
        // Steam gives up so fast that nobody may have seen it waiting.
        val lost = found.storesIn(LoginState.MISSED) intersect instance.signedInStores.toSet()
        (found.thatNeedUser() + lost - known).forEach {
            val notification = StoreNeedsUser(bots.nameOf(instance), it.logName)
            events.publishEvent(UserNotification(instance.userId, notification, instance.id))
        }
        transaction.executeWithoutResult {
            val current = instances.findLockedById(instance.id) ?: return@executeWithoutResult
            val missed = found.storesIn(LoginState.MISSED)
            // From now on LootPanel wants to claim there itself, but the container still tries until its next start.
            if (missed.any { !it.needsBrowser }) current.settingsChangedAt = clock.instant()
            current.signedInStores = (current.signedInStores + found.storesIn(LoginState.SIGNED_IN) - missed).distinct()
            events.publishEvent(InstanceChanged(current))
        }
    }

    /** Otherwise the bot would never claim again. */
    private fun endForgottenLogin(instance: Instance) {
        val minutes = instance.claimSettings?.loginMinutes ?: return
        val end = instance.lastStartedAt?.plus(Duration.ofMinutes(minutes.toLong())) ?: return
        if (clock.instant().isAfter(end)) {
            val _ = lifecycle.restart(instance.id)
        }
    }

    private fun List<StoreLogin>.thatNeedUser() = storesIn(LoginState.WAITING) + storesIn(LoginState.CAPTCHA)

    private fun List<StoreLogin>.storesIn(state: LoginState) =
        filter { it.state == state }.mapTo(mutableSetOf(), StoreLogin::store)

    private companion object {
        /** Enough for several runs. */
        const val RECENT_LINES = 3_000
    }
}
