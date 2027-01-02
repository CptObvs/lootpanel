package io.github.cptobvs.lootpanel.leaderboard

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalDate

/** What a user has bet in the casino on a day, in all rounds that are over. */
data class CasinoStake(val userId: String, val day: LocalDate, val stake: Long)

@Repository
class CasinoStakeRepository(private val jdbc: JdbcClient) {
    fun findAll(): List<CasinoStake> = jdbc.sql("SELECT user_id, day, stake FROM casino_stakes")
        .query { row, _ ->
            CasinoStake(row.getString("user_id"), row.getObject("day", LocalDate::class.java), row.getLong("stake"))
        }
        .list()

    fun add(userId: String, day: LocalDate, stake: Long) {
        jdbc.sql("INSERT INTO casino_stakes (user_id, day, stake) VALUES (?, ?, 0) ON CONFLICT DO NOTHING")
            .params(userId, day).update()
        jdbc.sql("UPDATE casino_stakes SET stake = stake + ? WHERE user_id = ? AND day = ?")
            .params(stake, userId, day).update()
    }
}
