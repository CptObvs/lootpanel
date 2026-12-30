package io.github.cptobvs.lootpanel.steam

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

data class KnownGame(val appId: Long, val name: String, val cardsLeft: Int, val cardsCollected: Int)

/** Games with cards, because a Steam bot forgets those that it skips or has finished. */
@Repository
class SteamGameRepository(private val jdbc: JdbcClient) {
    fun findAll(instanceId: String): List<KnownGame> =
        jdbc.sql("SELECT * FROM steam_games WHERE instance_id = ? ORDER BY name, app_id")
            .param(instanceId)
            .query { row, _ ->
                KnownGame(
                    appId = row.getLong("app_id"),
                    name = row.getString("name"),
                    cardsLeft = row.getInt("cards_left"),
                    cardsCollected = row.getInt("cards_collected"),
                )
            }
            .list()

    fun save(instanceId: String, game: KnownGame) {
        val isKnown = jdbc.sql(
            """UPDATE steam_games SET name = ?, cards_left = ?, cards_collected = ?
               WHERE instance_id = ? AND app_id = ?""",
        ).params(game.name, game.cardsLeft, game.cardsCollected, instanceId, game.appId).update() > 0
        if (isKnown) return
        jdbc.sql(
            """INSERT INTO steam_games (instance_id, app_id, name, cards_left, cards_collected)
               VALUES (?, ?, ?, ?, ?)""",
        ).params(instanceId, game.appId, game.name, game.cardsLeft, game.cardsCollected).update()
    }
}
