package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor

/**
 * @property points how much the channel points of all streamers have grown
 * @property xp what all of it and the daily chests are worth, see [Experience]
 */
data class Loot(val games: Int, val drops: Int, val points: Long, val xp: Int)

/** @property endsAt experience that the next level starts with */
data class Level(val number: Int, val startsAt: Int, val endsAt: Int)

/**
 * @property stores how many stores the games are from
 * @property longestStreak most days in a row with an opened chest
 */
data class LeaderboardEntry(
    val userId: String,
    val username: String,
    val flair: Flair?,
    val nameColor: NameColor?,
    val level: Level,
    val total: Loot,
    val lastThirtyDays: Loot,
    val stores: Int,
    val longestStreak: Int,
)

/**
 * @property xp what was in today's chest, null while it is closed
 * @property streak days in a row with an opened chest
 */
data class ChestResponse(val xp: Int?, val streak: Int)

data class VisibilityRequest(val visible: Boolean)
