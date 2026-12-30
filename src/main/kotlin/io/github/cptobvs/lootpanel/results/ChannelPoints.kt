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
    WEEKLY("weekly", "WEEKLY_REWARDS"),
    RAID("raid", "RAID"),
    PREDICTION("prediction", "PREDICTION"),
    OTHER("other", null),
    ;

    companion object {
        fun of(reason: String) = entries.find { it.reason == reason } ?: OTHER
    }
}

/** @property daysLeft at the speed of the last weeks. Null if that is unknown, more than a year or no longer needed. */
data class GoalProgress(val title: String?, val cost: Long, val daysLeft: Int?)

/**
 * @property points null while they are not known
 * @property missing Twitch does not know the name any more
 * @property days the changes of the last 30 days, the oldest first
 */
data class StreamerPoints(
    val name: String,
    val online: Boolean,
    val missing: Boolean,
    val points: Long?,
    val today: Long,
    val days: List<Long>,
    val goal: GoalProgress?,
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
