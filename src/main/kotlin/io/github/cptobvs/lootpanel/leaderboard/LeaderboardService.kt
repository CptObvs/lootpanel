package io.github.cptobvs.lootpanel.leaderboard

interface LeaderboardService {
    /** Everyone who has collected something. */
    fun entries(): List<LeaderboardEntry>

    fun chest(userId: String): ChestResponse

    /** Opens today's chest. Opening it again changes nothing. */
    fun openChest(userId: String): ChestResponse
}
