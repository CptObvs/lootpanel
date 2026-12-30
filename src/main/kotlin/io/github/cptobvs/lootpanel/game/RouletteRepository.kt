package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

data class PlacedBets(val player: RoulettePlayer, val stake: Long, val placedAt: Instant)

@Repository
class RouletteRepository(private val jdbc: JdbcClient, private val json: JsonMapper) {
    /** The first one first. */
    fun findBets(): List<PlacedBets> = jdbc.sql(
        """
        SELECT user_id, username, flair, name_color, bets, stake, ready, placed_at
        FROM roulette_bets JOIN users ON users.id = user_id ORDER BY placed_at, user_id
        """,
    ).query { row, _ ->
        PlacedBets(
            player = RoulettePlayer(
                userId = row.getString("user_id"),
                username = row.getString("username"),
                flair = row.getString("flair")?.let(Flair::valueOf),
                nameColor = row.getString("name_color")?.let(NameColor::valueOf),
                bets = json.readValue<List<RouletteBet>>(row.getString("bets")),
                ready = row.getBoolean("ready"),
            ),
            stake = row.getLong("stake"),
            placedAt = row.getObject("placed_at", OffsetDateTime::class.java).toInstant(),
        )
    }.list()

    fun addBets(userId: String, bets: List<RouletteBet>, ready: Boolean, placedAt: Instant) {
        jdbc.sql("INSERT INTO roulette_bets (user_id, bets, stake, ready, placed_at) VALUES (?, ?, ?, ?, ?)")
            .params(
                userId,
                json.writeValueAsString(bets),
                bets.sumOf(RouletteBet::amount),
                ready,
                placedAt.atOffset(ZoneOffset.UTC),
            ).update()
    }

    fun deleteBets(userId: String) {
        jdbc.sql("DELETE FROM roulette_bets WHERE user_id = ?").param(userId).update()
    }

    fun deleteAllBets() {
        jdbc.sql("DELETE FROM roulette_bets").update()
    }

    fun addSpin(id: String, number: Int, time: Instant) {
        jdbc.sql("INSERT INTO roulette_spins (id, number, spun_at) VALUES (?, ?, ?)")
            .params(id, number, time.atOffset(ZoneOffset.UTC)).update()
    }

    /** The newest first. */
    fun findNumbers(count: Int): List<Int> =
        jdbc.sql("SELECT number FROM roulette_spins ORDER BY spun_at DESC LIMIT ?").param(count)
            .query { row, _ -> row.getInt("number") }.list()

    fun deleteSpinsBefore(time: Instant) {
        jdbc.sql("DELETE FROM roulette_spins WHERE spun_at < ?").param(time.atOffset(ZoneOffset.UTC)).update()
    }
}
