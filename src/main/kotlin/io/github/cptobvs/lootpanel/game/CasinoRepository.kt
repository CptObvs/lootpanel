package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@Repository
class CasinoRepository(private val jdbc: JdbcClient) {
    /** The round as JSON. Waits for other moves of this user. */
    fun findLockedRound(userId: String): String? =
        jdbc.sql("SELECT state FROM blackjack_rounds WHERE user_id = ? FOR UPDATE").param(userId)
            .query(String::class.java).optional().orElse(null)

    fun findRound(userId: String): String? =
        jdbc.sql("SELECT state FROM blackjack_rounds WHERE user_id = ?").param(userId)
            .query(String::class.java).optional().orElse(null)

    fun saveRound(userId: String, state: String) {
        val isNew = jdbc.sql("UPDATE blackjack_rounds SET state = ? WHERE user_id = ?").params(state, userId)
            .update() == 0
        if (isNew) {
            jdbc.sql("INSERT INTO blackjack_rounds (user_id, state) VALUES (?, ?)").params(userId, state).update()
        }
    }

    /** Only remembers a [gain] that others want to hear about. */
    fun addBigWin(userId: String, game: CasinoGame, gain: Long, time: Instant) {
        if (gain < BIG_WIN) return
        jdbc.sql("INSERT INTO big_wins (id, user_id, game, amount, won_at) VALUES (?, ?, ?, ?, ?)")
            .params(UUID.randomUUID().toString(), userId, game.name, gain, time.atOffset(ZoneOffset.UTC)).update()
    }

    /** The biggest first. Not of blocked users, and of those who hide only for themselves. */
    fun findWins(userId: String, since: Instant, count: Int): List<BigWin> =
        jdbc.sql(
            """
            SELECT username, flair, name_color, game, amount FROM big_wins JOIN users ON users.id = user_id
            WHERE won_at > ? AND NOT blocked AND (on_leaderboard OR user_id = ?)
            ORDER BY amount DESC, won_at DESC LIMIT ?
            """,
        )
            .params(since.atOffset(ZoneOffset.UTC), userId, count)
            .query { row, _ ->
                BigWin(
                    username = row.getString("username"),
                    flair = row.getString("flair")?.let(Flair::valueOf),
                    nameColor = row.getString("name_color")?.let(NameColor::valueOf),
                    game = CasinoGame.valueOf(row.getString("game")),
                    amount = row.getLong("amount"),
                )
            }
            .list()

    fun deleteWinsBefore(time: Instant) {
        jdbc.sql("DELETE FROM big_wins WHERE won_at < ?").param(time.atOffset(ZoneOffset.UTC)).update()
    }

    private companion object {
        const val BIG_WIN = 100L
    }
}
