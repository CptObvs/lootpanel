package io.github.cptobvs.lootpanel.leaderboard

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalDate

data class OpenedChest(val day: LocalDate, val xp: Int)

@Repository
class OpenedChestRepository(private val jdbc: JdbcClient) {
    fun findAll(userId: String): List<OpenedChest> =
        jdbc.sql("SELECT day, xp FROM opened_chests WHERE user_id = ?")
            .param(userId)
            .query { row, _ -> OpenedChest(row.getObject("day", LocalDate::class.java), row.getInt("xp")) }
            .list()

    /** Returns false if the chest of this day is already open. */
    fun add(userId: String, chest: OpenedChest): Boolean =
        jdbc.sql("INSERT INTO opened_chests (user_id, day, xp) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
            .params(userId, chest.day, chest.xp).update() > 0

    fun hasShield(userId: String): Boolean =
        jdbc.sql("SELECT streak_shields > 0 FROM users WHERE id = ?").param(userId).query(Boolean::class.java).single()

    fun useShield(userId: String) {
        jdbc.sql("UPDATE users SET streak_shields = streak_shields - 1 WHERE id = ? AND streak_shields > 0")
            .param(userId).update()
    }
}
