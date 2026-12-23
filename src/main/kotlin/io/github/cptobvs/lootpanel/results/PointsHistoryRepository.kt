package io.github.cptobvs.lootpanel.results

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalDate

data class PointsChange(val streamer: String, val day: LocalDate, val change: Long)

/** Keeps one row per streamer and day. */
@Repository
class PointsHistoryRepository(private val jdbc: JdbcClient) {
    /** A day starts with the points that the last one ended with, so that no change is lost between them. */
    fun record(instanceId: String, streamer: String, day: LocalDate, points: Long) {
        jdbc.sql(
            """
            MERGE INTO channel_points AS old
            USING (SELECT CAST(:points AS bigint) AS points) AS new
            ON old.instance_id = :instance AND old.streamer = :streamer AND old.day = :day
            WHEN MATCHED AND old.last_points <> new.points THEN UPDATE SET last_points = new.points
            WHEN NOT MATCHED THEN INSERT (instance_id, streamer, day, first_points, last_points)
            VALUES (:instance, :streamer, :day, coalesce((
                SELECT last_points FROM channel_points
                WHERE instance_id = :instance AND streamer = :streamer AND day < :day
                ORDER BY day DESC LIMIT 1
            ), new.points), new.points)
            """,
        )
            .param("instance", instanceId).param("streamer", streamer).param("day", day).param("points", points)
            .update()
    }

    fun changesSince(instanceId: String, day: LocalDate): List<PointsChange> =
        jdbc.sql(
            """
            SELECT streamer, day, last_points - first_points AS change FROM channel_points
            WHERE instance_id = ? AND day >= ?
            """,
        )
            .params(instanceId, day)
            .query { row, _ ->
                PointsChange(
                    streamer = row.getString("streamer"),
                    day = row.getObject("day", LocalDate::class.java),
                    change = row.getLong("change"),
                )
            }
            .list()
}
