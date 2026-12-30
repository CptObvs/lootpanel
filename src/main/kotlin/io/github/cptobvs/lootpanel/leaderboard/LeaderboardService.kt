package io.github.cptobvs.lootpanel.leaderboard

interface LeaderboardService {
    /** Everyone who has collected something, without others who hide. */
    fun entries(userId: String): List<LeaderboardEntry>

    fun show(userId: String, visible: Boolean)

    fun chest(userId: String): ChestResponse

    /** Opens today's chest. Opening it again changes nothing. */
    fun openChest(userId: String): ChestResponse
}
