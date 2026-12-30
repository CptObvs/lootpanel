package io.github.cptobvs.lootpanel.game

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

@Repository
class DuelRepository(private val jdbc: JdbcClient) {
    /** The latest first. */
    fun findAll(userId: String): List<Duel> =
        jdbc.sql("SELECT * FROM duels WHERE challenger_id = ? OR opponent_id = ? ORDER BY changed_at DESC")
            .params(userId, userId).query { row, _ -> read(row) }.list()

    /** Waits for other moves in the same duel. */
    fun findLocked(id: String): Duel? =
        jdbc.sql("SELECT * FROM duels WHERE id = ? FOR UPDATE").param(id).query {
            row,
            _,
            ->
            read(row)
        }.optional().orElse(null)

    fun findIdsUnchangedSince(time: Instant): List<String> =
        jdbc.sql("SELECT id FROM duels WHERE status = 'OPEN' AND changed_at < ?")
            .param(time.atOffset(ZoneOffset.UTC)).query { row, _ -> row.getString("id") }.list()

    /** Returns false if the two already have this game open. */
    fun add(duel: Duel): Boolean =
        jdbc.sql(
            """
            INSERT INTO duels (id, game, challenger_id, opponent_id, state, status, open_pair, changed_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
            """,
        ).params(
            duel.id,
            duel.game.name,
            duel.challengerId,
            duel.opponentId,
            duel.state,
            duel.status.name,
            "${duel.game} ${duel.players.sorted().joinToString(" ")}",
            duel.changedAt.atOffset(ZoneOffset.UTC),
        ).update() > 0

    fun update(duel: Duel) {
        jdbc.sql(
            """
            UPDATE duels SET state = :state, status = :status, winner_id = :winner, changed_at = :time,
            open_pair = CASE WHEN :status = 'OPEN' THEN open_pair END WHERE id = :id
            """,
        )
            .param("state", duel.state)
            .param("status", duel.status.name)
            .param("winner", duel.winnerId)
            .param("time", duel.changedAt.atOffset(ZoneOffset.UTC))
            .param("id", duel.id)
            .update()
    }

    fun deleteBefore(time: Instant) {
        jdbc.sql("DELETE FROM duels WHERE status <> 'OPEN' AND changed_at < ?")
            .param(time.atOffset(ZoneOffset.UTC)).update()
    }

    private fun read(row: ResultSet) = Duel(
        id = row.getString("id"),
        game = Game.valueOf(row.getString("game")),
        challengerId = row.getString("challenger_id"),
        opponentId = row.getString("opponent_id"),
        state = row.getString("state"),
        status = DuelStatus.valueOf(row.getString("status")),
        winnerId = row.getString("winner_id"),
        changedAt = row.getObject("changed_at", OffsetDateTime::class.java).toInstant(),
    )
}
