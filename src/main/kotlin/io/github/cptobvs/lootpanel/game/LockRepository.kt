package io.github.cptobvs.lootpanel.game

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalDate

@Repository
class LockRepository(private val jdbc: JdbcClient) {
    /** The code of a day. The first visitor decides it. */
    fun code(day: LocalDate, newCode: () -> String): String = find(day) ?: run {
        jdbc.sql("INSERT INTO daily_locks (day, code) VALUES (?, ?) ON CONFLICT DO NOTHING")
            .params(day, newCode()).update()
        find(day)!!
    }

    private fun find(day: LocalDate): String? =
        jdbc.sql("SELECT code FROM daily_locks WHERE day = ?").param(day)
            .query(String::class.java).optional().orElse(null)

    /** The guesses of a day by user id, in the order they were made. */
    fun guesses(day: LocalDate): Map<String, List<String>> =
        jdbc.sql("SELECT user_id, guess FROM lock_guesses WHERE day = ? ORDER BY number").param(day)
            .query { row, _ -> row.getString("user_id") to row.getString("guess") }.list()
            .groupBy({ it.first }, { it.second })

    /** Returns false if the user has already made this guess in another tab. */
    fun add(userId: String, day: LocalDate, number: Int, guess: String): Boolean =
        jdbc.sql("INSERT INTO lock_guesses (user_id, day, number, guess) VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING")
            .params(userId, day, number, guess).update() > 0

    fun deleteBefore(day: LocalDate) {
        jdbc.sql("DELETE FROM lock_guesses WHERE day < ?").param(day).update()
        jdbc.sql("DELETE FROM daily_locks WHERE day < ?").param(day).update()
    }
}
