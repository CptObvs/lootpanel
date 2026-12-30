package io.github.cptobvs.lootpanel.mine

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class MineRepository(private val jdbc: JdbcClient) {
    /** The state as JSON, a new one if there is none. Waits for other changes of this user. */
    fun findLocked(userId: String, newState: () -> String): String {
        val find = {
            jdbc.sql("SELECT state FROM mines WHERE user_id = ? FOR UPDATE").param(userId)
                .query(String::class.java).optional().orElse(null)
        }
        return find() ?: run {
            jdbc.sql("INSERT INTO mines (user_id, state, best_depth) VALUES (?, ?, 1) ON CONFLICT DO NOTHING")
                .params(userId, newState()).update()
            find()!!
        }
    }

    fun save(userId: String, state: String, depth: Int) {
        jdbc.sql("UPDATE mines SET state = ?, best_depth = GREATEST(best_depth, ?) WHERE user_id = ?")
            .params(state, depth, userId).update()
    }

    /** 0 before the first visit. */
    fun bestDepth(userId: String): Int =
        jdbc.sql("SELECT best_depth FROM mines WHERE user_id = ?").param(userId)
            .query(Int::class.java).optional().orElse(0)

    /** The state as JSON, without waiting for anybody. */
    fun find(userId: String): String? =
        jdbc.sql("SELECT state FROM mines WHERE user_id = ?").param(userId)
            .query(String::class.java).optional().orElse(null)

    /** The deepest first. Not of blocked users, and of those who hide only for themselves. */
    fun findBest(userId: String, count: Int): List<MineScore> = jdbc.sql(
        """
        SELECT username, flair, name_color, best_depth FROM mines JOIN users ON users.id = user_id
        WHERE best_depth > 1 AND NOT blocked AND (on_leaderboard OR user_id = ?)
        ORDER BY best_depth DESC, username LIMIT ?
        """,
    )
        .params(userId, count)
        .query { row, _ ->
            MineScore(
                username = row.getString("username"),
                flair = row.getString("flair")?.let(Flair::valueOf),
                nameColor = row.getString("name_color")?.let(NameColor::valueOf),
                depth = row.getInt("best_depth"),
            )
        }
        .list()
}
