package io.github.cptobvs.lootpanel.results

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalDate

data class PointsChange(val streamer: String, val day: LocalDate, val change: Long)

/** @property gained only the streamers whose points have grown, because spending does not count as a loss */
data class DailyPoints(val day: LocalDate, val change: Long, val gained: Long)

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

    /** The points of all bots together, by the id of their user. */
    fun dailyByUser(): Map<String, List<DailyPoints>> =
        jdbc.sql(
            """
            SELECT user_id, day, SUM(last_points - first_points) AS change,
                SUM(GREATEST(last_points - first_points, 0)) AS gained
            FROM channel_points JOIN miner_instances ON miner_instances.id = instance_id
            GROUP BY user_id, day
            """,
        )
            .query { row, _ ->
                row.getString("user_id") to DailyPoints(
                    day = row.getObject("day", LocalDate::class.java),
                    change = row.getLong("change"),
                    gained = row.getLong("gained"),
                )
            }
            .list()
            .groupBy({ it.first }, { it.second })
}
