package io.github.cptobvs.lootpanel.leaderboard

/** @property points how much the channel points of all streamers have grown */
data class Loot(val games: Int, val drops: Int, val points: Long)

data class LeaderboardEntry(val username: String, val total: Loot, val lastThirtyDays: Loot)
