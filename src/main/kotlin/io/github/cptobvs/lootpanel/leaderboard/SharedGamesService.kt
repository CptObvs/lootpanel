package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.bot.GameStore
import java.time.Instant

/** @property owners names of users, at least two */
data class SharedGame(val title: String, val owners: List<String>)

/**
 * A game that bots have claimed in the last days.
 *
 * @property time when the last of them did
 * @property owners names of users
 */
data class LatestFind(
    val title: String,
    val store: GameStore,
    val coverUrl: String,
    val time: Instant,
    val owners: List<String>,
)

interface SharedGamesService {
    /** Games that several users own and can play together online. Users who are not on the leaderboard do not count. */
    fun list(): List<SharedGame>

    /** What the bots of all users have claimed lately, the newest first. Also only of users on the leaderboard. */
    fun latest(): List<LatestFind>
}
