package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import io.github.cptobvs.lootpanel.user.UserBadge

/** Where experience comes from. [visiting] is for the daily chests and for being there. */
data class XpParts(val games: Int, val drops: Int, val points: Int, val visiting: Int, val casino: Int = 0) {
    fun sum() = games + drops + points + visiting + casino
}

/**
 * @property points how much the channel points of all streamers have grown
 * @property xp what all of it and the daily chests are worth, see [Experience]
 */
data class Loot(val games: Int, val drops: Int, val points: Long, val xp: Int, val xpParts: XpParts) {
    fun withCasino(casino: Int): Loot {
        val parts = xpParts.copy(casino = casino)
        return copy(xp = parts.sum(), xpParts = parts)
    }
}

/** @property endsAt experience that the next level starts with */
data class Level(val number: Int, val startsAt: Int, val endsAt: Int)

/** @property stakedToday coins bet in the casino today, see [Experience.ofCasino] */
data class UserExperience(val xp: Int, val level: Level, val stakedToday: Long)

/**
 * @property stores how many stores the games are from
 * @property longestStreak most days in a row with an opened chest
 * @property visits on how many days the user was there
 * @property coins the balance right now
 * @property depth the deepest chest in the mine, 0 before the first visit
 */
data class LeaderboardEntry(
    val userId: String,
    val username: String,
    val flair: Flair?,
    val nameColor: NameColor?,
    val badge: UserBadge?,
    val level: Level,
    val total: Loot,
    val lastThirtyDays: Loot,
    val stores: Int,
    val longestStreak: Int,
    val visits: Int,
    val depth: Int,
    val coins: Long = 0,
)

/**
 * @property xp what was in today's chest, null while it is closed
 * @property streak days in a row with an opened chest
 */
data class ChestResponse(val xp: Int?, val streak: Int)

data class VisibilityRequest(val visible: Boolean)
