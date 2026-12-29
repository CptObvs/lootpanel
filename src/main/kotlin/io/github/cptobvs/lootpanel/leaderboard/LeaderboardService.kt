package io.github.cptobvs.lootpanel.leaderboard

interface LeaderboardService {
    /** Everyone whose bots have collected something. */
    fun entries(): List<LeaderboardEntry>
}
