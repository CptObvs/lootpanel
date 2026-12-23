package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.console.ConsoleService
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.instance.TwitchActivations
import io.github.cptobvs.lootpanel.notification.TwitchLoginNeeded
import io.github.cptobvs.lootpanel.notification.UserNotification
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/** Finds the code for logging in to Twitch, which the points miner only prints to its output. */
@Component
class TwitchActivationWatcher(
    private val console: ConsoleService,
    private val bots: Bots,
    private val activations: TwitchActivations,
    private val events: ApplicationEventPublisher,
    private val transaction: TransactionTemplate,
) : InstanceWatcher {
    override val types = setOf(BotType.TWITCH_POINTS)

    override fun check(instance: Instance) {
        val activation = TwitchActivations.find(console.recentLines(instance, RECENT_LINES))
        if (!activations.update(instance.id, activation)) return
        transaction.executeWithoutResult { events.publishEvent(InstanceChanged(instance)) }
        if (activation != null) {
            val message = TwitchLoginNeeded(bots.nameOf(instance), activation.code, activation.url)
            events.publishEvent(UserNotification(instance.userId, message))
        }
    }

    private companion object {
        /** Once the bot is logged in, its output pushes the code out of these lines. */
        const val RECENT_LINES = 20
    }
}
