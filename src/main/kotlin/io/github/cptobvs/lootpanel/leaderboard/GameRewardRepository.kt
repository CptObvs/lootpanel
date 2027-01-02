package io.github.cptobvs.lootpanel.leaderboard

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalDate

data class GameReward(val day: LocalDate, val source: String, val xp: Int) {
    companion object {
        /** Followed by the time, see [LeaderboardService.visit]. */
        const val VISIT = "visit-"

        /** Followed by the number of the round on that day. */
        const val CASINO = "casino-"
    }
}

/** Application event: the leaderboard is out of date. */
data object LootChanged

@Repository
class GameRewardRepository(private val jdbc: JdbcClient) {
    fun findAll(userId: String): List<GameReward> =
        jdbc.sql("SELECT day, source, xp FROM game_rewards WHERE user_id = ?").param(userId)
            .query { row, _ ->
                GameReward(row.getObject("day", LocalDate::class.java), row.getString("source"), row.getInt("xp"))
            }
            .list()

    /** Returns false if the user was already rewarded for this on that day. */
    fun add(userId: String, day: LocalDate, source: String, xp: Int): Boolean =
        jdbc.sql("INSERT INTO game_rewards (user_id, day, source, xp) VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING")
            .params(userId, day, source, xp).update() > 0
}
