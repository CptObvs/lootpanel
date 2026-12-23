package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.GameStore
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/** Remembers which claimed games were already seen. */
@Repository
class ClaimedGameRepository(private val jdbc: JdbcClient) {
    /** Returns false if the game was known. */
    fun add(instanceId: String, store: GameStore, title: String): Boolean =
        jdbc.sql("INSERT INTO claimed_games VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
            .params(instanceId, store.value, title)
            .update() > 0
}
