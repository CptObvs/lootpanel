package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.console.ConsoleService
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.instance.StoreLogins
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/** Finds out which store waits for a login, so that the web app can guide the user. */
@Component
class StoreLoginWatcher(
    private val console: ConsoleService,
    private val logins: StoreLogins,
    private val events: ApplicationEventPublisher,
    private val transaction: TransactionTemplate,
) : InstanceWatcher {
    override val types = setOf(BotType.GAMES)

    override fun check(instance: Instance) {
        val found = StoreLogins.find(console.recentLines(instance, RECENT_LINES), instance.stores)
        if (!logins.update(instance, found)) return
        transaction.executeWithoutResult { events.publishEvent(InstanceChanged(instance)) }
    }

    private companion object {
        /** Enough for several runs. */
        const val RECENT_LINES = 3_000
    }
}
