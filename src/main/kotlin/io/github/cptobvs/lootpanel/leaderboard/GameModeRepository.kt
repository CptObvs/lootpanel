package io.github.cptobvs.lootpanel.leaderboard

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/** Which games can be played together online, by [simplified][io.github.cptobvs.lootpanel.cover.simplified] title. */
@Repository
class GameModeRepository(private val jdbc: JdbcClient) {
    fun findAll(): Map<String, Boolean> = jdbc.sql("SELECT title, is_online FROM game_modes")
        .query { row, _ -> row.getString("title") to row.getBoolean("is_online") }.list().toMap()

    fun add(title: String, isOnline: Boolean) {
        jdbc.sql("INSERT INTO game_modes (title, is_online) VALUES (?, ?) ON CONFLICT DO NOTHING")
            .params(title, isOnline).update()
    }
}
