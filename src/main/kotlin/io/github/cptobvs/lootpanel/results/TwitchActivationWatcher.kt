package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.console.ConsoleService
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.instance.TwitchActivations
import io.github.cptobvs.lootpanel.notification.TwitchLoginNeeded
import io.github.cptobvs.lootpanel.notification.UserNotification
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Clock

/** Finds the code for logging in to Twitch, which the points miner only prints to its output. */
@Component
class TwitchActivationWatcher(
    private val console: ConsoleService,
    private val points: PointsReader,
    private val bots: Bots,
    private val activations: TwitchActivations,
    private val events: ApplicationEventPublisher,
    private val updates: InstanceUpdates,
    private val clock: Clock,
) : InstanceWatcher {
    override val types = setOf(BotType.TWITCH_POINTS)

    override fun check(instance: Instance) {
        // With many bots, reading the output of each one all the time would keep the server busy for nothing.
        val isLoggedIn = points.isFresh(instance.id, clock.instant())
        val activation =
            if (isLoggedIn) null else TwitchActivations.find(console.recentLines(instance, RECENT_LINES))
        val isWaiting = activations[instance] != null
        if (!activations.update(instance, activation)) return
        // The code changes every half an hour until someone enters it. One message is enough.
        if (updates.publish(instance) && activation != null && !isWaiting) {
            val message = TwitchLoginNeeded(bots.nameOf(instance), activation.code, activation.url)
            events.publishEvent(UserNotification(instance.userId, message, instance.id))
        }
    }

    private companion object {
        /** In case a fork does not tell that it is logged in, its output pushes the code out of these lines. */
        const val RECENT_LINES = 20
    }
}
