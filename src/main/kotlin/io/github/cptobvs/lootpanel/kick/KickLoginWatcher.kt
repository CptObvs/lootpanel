package io.github.cptobvs.lootpanel.kick

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.instance.KickLogins
import io.github.cptobvs.lootpanel.notification.KickLoginNeeded
import io.github.cptobvs.lootpanel.notification.UserNotification
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/** Notices when a Kick miner needs a login, and when the user has finished it. */
@Component
class KickLoginWatcher(
    private val client: KickClient,
    private val logins: KickLogins,
    private val bots: Bots,
    private val events: ApplicationEventPublisher,
    private val transaction: TransactionTemplate,
) : InstanceWatcher {
    override val types = setOf(BotType.KICK_DROPS)

    override fun check(instance: Instance) {
        val login = client.login(instance) ?: return
        val previous = logins[instance]
        if (!logins.update(instance, login)) return
        transaction.executeWithoutResult { events.publishEvent(InstanceChanged(instance)) }
        val isNews = previous == null || previous.signedIn
        if (isNews && !login.signedIn) {
            events.publishEvent(UserNotification(instance.userId, KickLoginNeeded(bots.nameOf(instance))))
        }
    }
}
