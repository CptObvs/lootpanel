package io.github.cptobvs.lootpanel.results

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import java.time.LocalDate

/** How channel points were earned. */
enum class PointSource(
    @get:JsonValue override val value: String,
    /** What Twitch calls it. */
    val reason: String?,
) : NamedValue {
    WATCHING("watching", "WATCH"),
    BONUS("bonus", "CLAIM"),
    STREAK("streak", "WATCH_STREAK"),
    RAID("raid", "RAID"),
    PREDICTION("prediction", "PREDICTION"),
    OTHER("other", null),
    ;

    companion object {
        fun of(reason: String) = entries.find { it.reason == reason } ?: OTHER
    }
}

/**
 * @property points null while they are not known
 * @property days the changes of the last 30 days, the oldest first
 */
data class StreamerPoints(
    val name: String,
    val online: Boolean,
    val points: Long?,
    val today: Long,
    val lastSevenDays: Long,
    val days: List<Long>,
)

/** @property change can be negative, because users also spend points */
data class DayPoints(val day: LocalDate, val change: Long)

data class EarnedPoints(val source: PointSource, val points: Long)

/**
 * @property days the last 30 days, the oldest first
 * @property earned since the last start of the bot, the most first
 */
data class PointsResponse(
    val streamers: List<StreamerPoints>,
    val days: List<DayPoints>,
    val earned: List<EarnedPoints>,
)
