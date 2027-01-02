package io.github.cptobvs.lootpanel.leaderboard

interface LeaderboardService {
    /** Everyone who has collected something, without others who hide. */
    fun entries(userId: String): List<LeaderboardEntry>

    /** What the user has reached so far, 0 before they have collected anything. */
    fun experience(userId: String): UserExperience

    fun show(userId: String, visible: Boolean)

    /** The user has the page open. Called every few minutes, and worth a little experience for a while. */
    fun visit(userId: String)
}
