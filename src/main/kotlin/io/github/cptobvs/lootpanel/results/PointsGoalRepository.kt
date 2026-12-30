package io.github.cptobvs.lootpanel.results

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/** Streamers have lower-case names here. */
@Repository
class PointsGoalRepository(private val jdbc: JdbcClient) {
    fun findAll(instanceId: String): Map<String, PointsGoal> =
        jdbc.sql("SELECT streamer, title, cost, reached FROM points_goals WHERE instance_id = ?")
            .param(instanceId)
            .query { row, _ ->
                row.getString("streamer") to
                    PointsGoal(row.getString("title"), row.getLong("cost"), row.getBoolean("reached"))
            }
            .list()
            .toMap()

    fun save(instanceId: String, streamer: String, goal: PointsGoal) {
        jdbc.sql(
            """
            MERGE INTO points_goals AS old USING (SELECT 1 AS one) AS new
            ON old.instance_id = :instance AND old.streamer = :streamer
            WHEN MATCHED THEN UPDATE SET title = :title, cost = :cost, reached = :reached
            WHEN NOT MATCHED THEN INSERT (instance_id, streamer, title, cost, reached)
            VALUES (:instance, :streamer, :title, :cost, :reached)
            """,
        )
            .param("instance", instanceId).param("streamer", streamer)
            .param("title", goal.title).param("cost", goal.cost).param("reached", goal.reached)
            .update()
    }

    /** Returns false if that was known, or if there is another goal by now. */
    fun mark(instanceId: String, streamer: String, cost: Long, reached: Boolean): Boolean =
        jdbc.sql(
            """
            UPDATE points_goals SET reached = :reached
            WHERE instance_id = :instance AND streamer = :streamer AND cost = :cost AND reached <> :reached
            """,
        )
            .param("instance", instanceId).param("streamer", streamer)
            .param("cost", cost).param("reached", reached)
            .update() > 0

    fun remove(instanceId: String, streamer: String) {
        jdbc.sql("DELETE FROM points_goals WHERE instance_id = ? AND streamer = ?")
            .params(instanceId, streamer).update()
    }
}
