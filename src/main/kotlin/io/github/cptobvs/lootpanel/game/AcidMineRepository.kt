package io.github.cptobvs.lootpanel.game

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/** The visits as JSON. */
@Repository
class AcidMineRepository(private val jdbc: JdbcClient) {
    fun find(userId: String): String? = jdbc.sql("SELECT state FROM acid_mine_visits WHERE user_id = ?").param(userId)
        .query(String::class.java).optional().orElse(null)

    /** Waits for other moves of this user. */
    fun findLocked(userId: String): String? =
        jdbc.sql("SELECT state FROM acid_mine_visits WHERE user_id = ? FOR UPDATE").param(userId)
            .query(String::class.java).optional().orElse(null)

    /** False if another request was the first one. */
    fun add(userId: String, state: String) =
        jdbc.sql("INSERT INTO acid_mine_visits (user_id, state) VALUES (?, ?) ON CONFLICT DO NOTHING")
            .params(userId, state).update() > 0

    fun save(userId: String, state: String) {
        jdbc.sql("UPDATE acid_mine_visits SET state = ? WHERE user_id = ?").params(state, userId).update()
    }
}
