package io.github.cptobvs.lootpanel.mine

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/** The current layer. */
data class ShaftState(val layer: Int, val metres: Long)

data class ShaftHelper(val username: String, val flair: Flair?, val nameColor: NameColor?, val metres: Long)

/**
 * What all users dig together: a metre for everything they break and each coin. Everybody who has helped with a layer is rewarded
 * once it is done, but only when they look themselves. So nobody ever has to wait for the coins of others.
 */
@Component
class SharedShaft(private val jdbc: JdbcClient) {
    fun state(): ShaftState = read("")

    /** Other helpers wait until the end of the transaction, so this comes last. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun dig(userId: String, metres: Long) {
        if (metres <= 0) return
        var (layer, done) = read("FOR UPDATE")
        var left = metres
        while (left > 0) {
            val part = minOf(left, goal(layer) - done)
            help(userId, layer, part)
            left -= part
            done += part
            if (done == goal(layer)) {
                layer++
                done = 0
            }
        }
        jdbc.sql("UPDATE shared_shaft SET layer = ?, metres = ?").params(layer, done).update()
    }

    /** How many layers are done for which the user has not been rewarded yet. From now on they are. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun collect(userId: String): Int = jdbc.sql(
        """
        UPDATE shared_shaft_helpers SET rewarded = true
        WHERE user_id = ? AND NOT rewarded AND layer < (SELECT layer FROM shared_shaft)
        """,
    ).param(userId).update()

    fun metresOf(userId: String, layer: Int): Long =
        jdbc.sql("SELECT metres FROM shared_shaft_helpers WHERE user_id = ? AND layer = ?").params(userId, layer)
            .query(Long::class.java).optional().orElse(0)

    /** Those who have dug most in this layer. Without blocked users, and those who hide only see themselves. */
    fun findHelpers(userId: String, layer: Int, count: Int): List<ShaftHelper> = jdbc.sql(
        """
        SELECT username, flair, name_color, metres FROM shared_shaft_helpers JOIN users ON users.id = user_id
        WHERE layer = ? AND NOT blocked AND (on_leaderboard OR user_id = ?)
        ORDER BY metres DESC, username LIMIT ?
        """,
    )
        .params(layer, userId, count)
        .query { row, _ ->
            ShaftHelper(
                username = row.getString("username"),
                flair = row.getString("flair")?.let(Flair::valueOf),
                nameColor = row.getString("name_color")?.let(NameColor::valueOf),
                metres = row.getLong("metres"),
            )
        }
        .list()

    private fun read(lock: String) = jdbc.sql("SELECT layer, metres FROM shared_shaft $lock")
        .query { row, _ -> ShaftState(row.getInt("layer"), row.getLong("metres")) }.single()

    private fun help(userId: String, layer: Int, metres: Long) {
        jdbc.sql("INSERT INTO shared_shaft_helpers (layer, user_id, metres) VALUES (?, ?, 0) ON CONFLICT DO NOTHING")
            .params(layer, userId).update()
        jdbc.sql("UPDATE shared_shaft_helpers SET metres = metres + ? WHERE layer = ? AND user_id = ?")
            .params(metres, layer, userId).update()
    }

    companion object {
        /** What each helper gets for a layer. The star counts in their own mine. */
        const val STARS = 1
        const val COINS = 25L
        private const val METRES_PER_LAYER = 100L

        /** Every layer is harder than the one before. */
        fun goal(layer: Int) = METRES_PER_LAYER * layer
    }
}
