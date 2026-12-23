package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotFiles
import org.springframework.stereotype.Component

/** What a points miner knows right now. Streamers have lower-case names. */
data class CurrentPoints(val streamers: Map<String, Streamer>, val earned: Map<PointSource, Long>) {
    data class Streamer(val points: Long, val online: Boolean)

    companion object {
        val NONE = CurrentPoints(emptyMap(), emptyMap())
    }
}

/** Reads the file that the script of the points miner (twitch-points.py) keeps up to date. */
@Component
class PointsReader(private val files: BotFiles) {
    fun read(instanceId: String): CurrentPoints {
        val content = files.readJson(instanceId, FILE) ?: return CurrentPoints.NONE
        return CurrentPoints(
            streamers = content.path("streamers").properties().associate { (name, streamer) ->
                name to
                    CurrentPoints.Streamer(streamer.path("points").asLong(0), streamer.path("online").asBoolean(false))
            },
            earned = content.path("earned").properties()
                .groupingBy { (reason, _) -> PointSource.of(reason) }
                .fold(0L) { sum, (_, points) -> sum + points.asLong(0) },
        )
    }

    private companion object {
        const val FILE = "points.json"
    }
}
