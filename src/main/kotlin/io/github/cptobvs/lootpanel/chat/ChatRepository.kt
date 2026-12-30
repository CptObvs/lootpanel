package io.github.cptobvs.lootpanel.chat

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import io.github.cptobvs.lootpanel.user.UserBadge
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

@Repository
class ChatRepository(private val jdbc: JdbcClient) {
    /** The oldest first. */
    fun findLatest(count: Int): List<ChatMessage> =
        jdbc.sql(
            """
            SELECT chat_messages.id, user_id, username, flair, name_color, message, loud, sent_at,
                CASE WHEN badge_until > CURRENT_TIMESTAMP THEN badge END AS current_badge
            FROM chat_messages
            JOIN users ON users.id = user_id ORDER BY sent_at DESC LIMIT ?
            """,
        )
            .param(count)
            .query { row, _ ->
                ChatMessage(
                    id = row.getString("id"),
                    userId = row.getString("user_id"),
                    username = row.getString("username"),
                    flair = row.getString("flair")?.let(Flair::valueOf),
                    nameColor = row.getString("name_color")?.let(NameColor::valueOf),
                    badge = row.getString("current_badge")?.let(UserBadge::valueOf),
                    message = row.getString("message"),
                    loud = row.getBoolean("loud"),
                    sentAt = row.getObject("sent_at", OffsetDateTime::class.java).toInstant(),
                )
            }
            .list()
            .reversed()

    fun findAuthorId(id: String): String? =
        jdbc.sql("SELECT user_id FROM chat_messages WHERE id = ?").param(id)
            .query(String::class.java).optional().orElse(null)

    fun add(message: ChatMessage) {
        jdbc.sql("INSERT INTO chat_messages (id, user_id, message, loud, sent_at) VALUES (?, ?, ?, ?, ?)")
            .params(message.id, message.userId, message.message, message.loud, message.sentAt.atOffset(ZoneOffset.UTC))
            .update()
    }

    fun delete(id: String) {
        jdbc.sql("DELETE FROM chat_messages WHERE id = ?").param(id).update()
    }

    fun deleteBefore(time: Instant) {
        jdbc.sql("DELETE FROM chat_messages WHERE sent_at < ?").param(time.atOffset(ZoneOffset.UTC)).update()
    }
}
