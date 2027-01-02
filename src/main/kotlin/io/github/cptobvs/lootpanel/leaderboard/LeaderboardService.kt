package io.github.cptobvs.lootpanel.leaderboard

interface LeaderboardService {
    /** Everyone who has collected something, without others who hide. */
    fun entries(userId: String): List<LeaderboardEntry>

    fun show(userId: String, visible: Boolean)

    /** The user has the page open. Called every few minutes, and worth a little experience for a while. */
    fun visit(userId: String)

    /** The user has played a round in the casino, no matter for how much. The first ones of a day are worth a little. */
    fun playRound(userId: String)
}
