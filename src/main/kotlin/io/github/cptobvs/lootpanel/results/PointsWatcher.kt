package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.notification.PointsGoalReached
import io.github.cptobvs.lootpanel.notification.UserNotification
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate

/** Records the channel points of every day, and tells users when they have enough for what they save for. */
@Component
class PointsWatcher(
    private val reader: PointsReader,
    private val history: PointsHistoryRepository,
    private val goals: PointsGoalRepository,
    private val events: ApplicationEventPublisher,
    private val properties: AppProperties,
    private val clock: Clock,
) : InstanceWatcher {
    override val types = setOf(BotType.TWITCH_POINTS)

    override fun check(instance: Instance) {
        val today = LocalDate.now(clock.withZone(properties.bots.timezone))
        val points = reader.read(instance.id).streamers
            .mapValues { (_, streamer) -> streamer.points }
            .filterValues { it > 0 } // The miner has not asked Twitch yet.
        points.forEach { (name, current) -> history.record(instance.id, name, today, current) }
        goals.findAll(instance.id).forEach { (name, goal) -> points[name]?.let { check(instance, name, goal, it) } }
    }

    private fun check(instance: Instance, name: String, goal: PointsGoal, points: Long) {
        // Who has spent the points saves again. Small bets of the miner do not count.
        val isReached = points >= if (goal.reached) goal.cost * STILL_REACHED / 100 else goal.cost
        if (isReached == goal.reached || !goals.mark(instance.id, name, goal.cost, isReached) || !isReached) return
        val streamer = instance.streamers.find { it.equals(name, ignoreCase = true) } ?: return
        val message = PointsGoalReached(streamer, goal.title, goal.cost)
        events.publishEvent(UserNotification(instance.userId, message, instance.id))
    }

    private companion object {
        /** In percent of the goal. */
        const val STILL_REACHED = 80
    }
}
