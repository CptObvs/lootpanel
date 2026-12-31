package io.github.cptobvs.lootpanel.leaderboard

/** @property owners names of users, at least two */
data class SharedGame(val title: String, val owners: List<String>)

interface SharedGamesService {
    /** Games that several users own and can play together online. Users who are not on the leaderboard do not count. */
    fun list(): List<SharedGame>
}
