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
            """INSERT INTO claimed_drops (instance_id, claimed_at, reward, campaign, game, drop_id)
               VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING""",
        ).params(
            // A list, because the other variant takes no null.
            listOf(
                instanceId,
                drop.claimedAt.atOffset(ZoneOffset.UTC),
                drop.reward,
                drop.campaign,
                drop.game,
                drop.dropId,
            ),
        ).update() > 0

    /** Whether another bot of the same user has already claimed it. */
    fun isRepeat(instanceId: String, drop: ClaimedDrop): Boolean = drop.dropId != null &&
        jdbc.sql(
            """SELECT count(*) FROM claimed_drops d JOIN miner_instances i ON i.id = d.instance_id
               WHERE i.user_id = (SELECT user_id FROM miner_instances WHERE id = ?)
                 AND i.id <> ? AND d.drop_id = ? AND d.claimed_at < ?""",
        ).params(instanceId, instanceId, drop.dropId, drop.claimedAt.atOffset(ZoneOffset.UTC))
            .query(Int::class.java).single() > 0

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
                    dropId = row.getString("drop_id"),
                )
            }
            .list()
}
