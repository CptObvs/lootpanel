package io.github.cptobvs.lootpanel.shop

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Repository
class ShopRepository(private val jdbc: JdbcClient) {
    /** The cheapest first. */
    fun findRewards(): List<Reward> =
        jdbc.sql("$REWARDS ORDER BY price, title").query { row, _ -> reward(row) }.list()

    /** Without waiting for anybody else. */
    fun findReward(id: String): Reward? =
        jdbc.sql("$REWARDS WHERE shop_rewards.id = ?").param(id).query { row, _ -> reward(row) }
            .optional().orElse(null)

    /** Waits for others who buy the same. Returns false if it is gone. */
    fun lockReward(id: String): Boolean =
        jdbc.sql("SELECT id FROM shop_rewards WHERE id = ? FOR UPDATE").param(id)
            .query(String::class.java).optional().isPresent

    fun countOffers(sellerId: String): Int =
        jdbc.sql("SELECT count(*) FROM shop_rewards WHERE seller_id = ?").param(sellerId)
            .query(Int::class.java).single()

    fun add(reward: Reward) {
        jdbc.sql(
            """
            INSERT INTO shop_rewards (id, title, note, price, seller_id, approved, url, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
        ).params(
            listOf(
                reward.id,
                reward.title,
                reward.note,
                reward.price,
                reward.sellerId,
                reward.approved,
                reward.url,
                reward.createdAt.atOffset(ZoneOffset.UTC),
            ),
        ).update()
    }

    fun addItems(rewardId: String, items: List<String>) = items.forEach {
        jdbc.sql("INSERT INTO shop_items (id, reward_id, content) VALUES (?, ?, ?)")
            .params(UUID.randomUUID().toString(), rewardId, it).update()
    }

    /** Only while the reward is locked. */
    fun takeItem(rewardId: String): String? {
        val (id, content) = jdbc.sql("SELECT id, content FROM shop_items WHERE reward_id = ? LIMIT 1").param(rewardId)
            .query { row, _ -> row.getString("id") to row.getString("content") }.optional().orElse(null) ?: return null
        jdbc.sql("DELETE FROM shop_items WHERE id = ?").param(id).update()
        return content
    }

    fun findItems(rewardId: String): List<String> =
        jdbc.sql("SELECT content FROM shop_items WHERE reward_id = ?").param(rewardId)
            .query { row, _ -> row.getString("content") }.list()

    /** Never replaces what somebody has chosen. */
    fun link(id: String, url: String) {
        jdbc.sql("UPDATE shop_rewards SET url = ? WHERE id = ? AND url IS NULL").params(url, id).update()
    }

    fun approve(id: String): Boolean =
        jdbc.sql("UPDATE shop_rewards SET approved = true WHERE id = ?").param(id).update() > 0

    fun delete(id: String): Boolean = jdbc.sql("DELETE FROM shop_rewards WHERE id = ?").param(id).update() > 0

    /** The latest first. */
    fun findPurchases(userId: String): List<StoredPurchase> =
        jdbc.sql("$PURCHASES WHERE user_id = ? ORDER BY bought_at DESC").param(userId)
            .query { row, _ -> purchase(row) }.list()

    fun findLatestPurchases(count: Int): List<StoredPurchase> =
        jdbc.sql("$PURCHASES ORDER BY bought_at DESC LIMIT ?").param(count).query { row, _ -> purchase(row) }.list()

    fun findPurchase(id: String): StoredPurchase? =
        jdbc.sql("$PURCHASES WHERE shop_purchases.id = ?").param(id).query { row, _ -> purchase(row) }
            .optional().orElse(null)

    fun addPurchase(purchase: StoredPurchase) {
        jdbc.sql(
            """
            INSERT INTO shop_purchases (id, user_id, seller_id, title, content, price, url, refunded, bought_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
        ).params(
            listOf(
                purchase.id,
                purchase.userId,
                purchase.sellerId,
                purchase.title,
                purchase.content,
                purchase.price,
                purchase.url,
                purchase.refunded,
                purchase.boughtAt.atOffset(ZoneOffset.UTC),
            ),
        ).update()
    }

    /** Returns false if it was refunded before. */
    fun refund(id: String): Boolean =
        jdbc.sql("UPDATE shop_purchases SET refunded = true WHERE id = ? AND NOT refunded").param(id).update() > 0

    /** So that one user cannot take all of them. */
    fun hasTakenFree(userId: String, title: String): Boolean = jdbc.sql(
        "SELECT EXISTS (SELECT 1 FROM shop_purchases WHERE user_id = ? AND title = ? AND price = 0 AND NOT refunded)",
    ).params(userId, title).query(Boolean::class.java).single()

    /** Whether it is on offer or was sold. */
    fun hasOffered(sellerId: String, content: String): Boolean = jdbc.sql(
        """
        SELECT EXISTS (
            SELECT 1 FROM shop_items JOIN shop_rewards ON shop_rewards.id = reward_id
            WHERE seller_id = :seller AND content = :content
        ) OR EXISTS (SELECT 1 FROM shop_purchases WHERE seller_id = :seller AND content = :content)
        """,
    ).param("seller", sellerId).param("content", content).query(Boolean::class.java).single()

    fun findFlairs(userId: String): Set<Flair> =
        jdbc.sql("SELECT flair FROM owned_flairs WHERE user_id = ?").param(userId)
            .query { row, _ -> Flair.valueOf(row.getString("flair")) }.set()

    /** Returns false if the user already has it. */
    fun addFlair(userId: String, flair: Flair): Boolean =
        jdbc.sql("INSERT INTO owned_flairs (user_id, flair) VALUES (?, ?) ON CONFLICT DO NOTHING")
            .params(userId, flair.name).update() > 0

    fun findNameColors(userId: String): Set<NameColor> =
        jdbc.sql("SELECT color FROM owned_name_colors WHERE user_id = ?").param(userId)
            .query { row, _ -> NameColor.valueOf(row.getString("color")) }.set()

    /** Returns false if the user already has it. */
    fun addNameColor(userId: String, color: NameColor): Boolean =
        jdbc.sql("INSERT INTO owned_name_colors (user_id, color) VALUES (?, ?) ON CONFLICT DO NOTHING")
            .params(userId, color.name).update() > 0

    fun countShields(userId: String): Int =
        jdbc.sql("SELECT streak_shields FROM users WHERE id = ?").param(userId).query(Int::class.java).single()

    /** Returns false if the user already has [most]. */
    fun addShield(userId: String, most: Int): Boolean =
        jdbc.sql("UPDATE users SET streak_shields = streak_shields + 1 WHERE id = ? AND streak_shields < ?")
            .params(userId, most).update() > 0

    private fun reward(row: ResultSet) = Reward(
        id = row.getString("id"),
        title = row.getString("title"),
        note = row.getString("note"),
        price = row.getLong("price"),
        sellerId = row.getString("seller_id"),
        sellerName = row.getString("username"),
        approved = row.getBoolean("approved"),
        stock = row.getInt("stock"),
        url = row.getString("url"),
        createdAt = row.getObject("created_at", OffsetDateTime::class.java).toInstant(),
    )

    private fun purchase(row: ResultSet) = StoredPurchase(
        id = row.getString("id"),
        userId = row.getString("user_id"),
        username = row.getString("username"),
        sellerId = row.getString("seller_id"),
        title = row.getString("title"),
        content = row.getString("content"),
        price = row.getLong("price"),
        url = row.getString("url"),
        refunded = row.getBoolean("refunded"),
        boughtAt = row.getObject("bought_at", OffsetDateTime::class.java).toInstant(),
    )

    private companion object {
        const val REWARDS = """
            SELECT shop_rewards.*, username,
                (SELECT count(*) FROM shop_items WHERE reward_id = shop_rewards.id) AS stock
            FROM shop_rewards LEFT JOIN users ON users.id = seller_id"""
        const val PURCHASES = """
            SELECT shop_purchases.*, username FROM shop_purchases JOIN users ON users.id = user_id"""
    }
}
