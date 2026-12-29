package io.github.cptobvs.lootpanel.leaderboard

import org.springframework.dao.DuplicateKeyException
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
        try {
            jdbc.sql("INSERT INTO opened_chests (user_id, day, xp) VALUES (?, ?, ?)")
                .params(userId, chest.day, chest.xp).update()
            true
        } catch (_: DuplicateKeyException) {
            // Clicked twice, or in two tabs.
            false
        }
}
