package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate

/** Records the channel points of every day. */
@Component
class PointsWatcher(
    private val reader: PointsReader,
    private val history: PointsHistoryRepository,
    private val properties: AppProperties,
    private val clock: Clock,
) : InstanceWatcher {
    override val types = setOf(BotType.TWITCH_POINTS)

    override fun check(instance: Instance) {
        val today = LocalDate.now(clock.withZone(properties.bots.timezone))
        reader.read(instance.id).streamers
            .filterValues { it.points > 0 } // The miner has not asked Twitch yet.
            .forEach { (name, streamer) -> history.record(instance.id, name, today, streamer.points) }
    }
}
