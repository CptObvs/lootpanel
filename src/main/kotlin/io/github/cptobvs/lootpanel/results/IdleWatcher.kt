package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.instance.IdleBots
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.instance.PerRun
import io.github.cptobvs.lootpanel.instance.TwitchActivations
import io.github.cptobvs.lootpanel.notification.BotEarnsNothing
import io.github.cptobvs.lootpanel.notification.UserNotification
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Finds points miners that run but get no points. Everything looks fine then, only the numbers stand still. */
@Component
class IdleWatcher(
    private val reader: PointsReader,
    private val idleBots: IdleBots,
    private val activations: TwitchActivations,
    private val bots: Bots,
    private val updates: InstanceUpdates,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : InstanceWatcher {
    override val types = setOf(BotType.TWITCH_POINTS)

    /** @property since when the points have been the same while somebody was live */
    private data class Progress(val points: Long, val since: Instant, val reported: Boolean)

    private val progress = PerRun<Progress>()

    override fun check(instance: Instance) {
        // Whoever has no points has not turned them on. Only two are watched at once, so one alone says nothing.
        val streamers = reader.read(instance.id).streamers.values.filter { it.points > 0 }
        val points = streamers.sumOf { it.points }
        val now = clock.instant()
        val before = progress[instance]
        // The file can still be from the last run while the bot waits for its login.
        val couldEarn = activations[instance] == null && streamers.any(CurrentPoints.Streamer::online)
        val current = before?.takeIf { couldEarn && it.points == points }
            ?: Progress(points, now, before?.reported == true)
        val isIdle = current.since <= now - PATIENCE
        progress.update(instance, current.copy(reported = current.reported || isIdle))

        if (!idleBots.update(instance, current.since.takeIf { isIdle })) return
        // Once per run is enough.
        if (updates.publish(instance) && isIdle && !current.reported) {
            events.publishEvent(UserNotification(instance.userId, BotEarnsNothing(bots.nameOf(instance)), instance.id))
        }
    }

    private companion object {
        /** Watching brings points every few minutes. */
        val PATIENCE: Duration = Duration.ofHours(3)
    }
}
