package io.github.cptobvs.lootpanel.results

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** Drops of the bots that do not remember them. */
@Repository
class ClaimedDropRepository(private val jdbc: JdbcClient) {
    /** False if the drop is known. */
    fun add(instanceId: String, drop: ClaimedDrop): Boolean =
        jdbc.sql(
            """INSERT INTO claimed_drops (instance_id, claimed_at, reward, campaign, game)
               VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING""",
        ).params(instanceId, drop.claimedAt.atOffset(ZoneOffset.UTC), drop.reward, drop.campaign, drop.game)
            .update() > 0

    /** The newest first. */
    fun findAll(instanceId: String): List<ClaimedDrop> =
        jdbc.sql("SELECT * FROM claimed_drops WHERE instance_id = ? ORDER BY claimed_at DESC")
            .param(instanceId)
            .query { row, _ ->
                ClaimedDrop(
                    game = row.getString("game"),
                    reward = row.getString("reward"),
                    campaign = row.getString("campaign"),
                    claimedAt = row.getObject("claimed_at", OffsetDateTime::class.java).toInstant(),
                )
            }
            .list()
}
