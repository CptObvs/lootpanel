package io.github.cptobvs.lootpanel.chat

import io.github.cptobvs.lootpanel.user.Flair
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
            SELECT chat_messages.id, user_id, username, flair, message, sent_at FROM chat_messages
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
                    message = row.getString("message"),
                    sentAt = row.getObject("sent_at", OffsetDateTime::class.java).toInstant(),
                )
            }
            .list()
            .reversed()

    fun findAuthorId(id: String): String? =
        jdbc.sql("SELECT user_id FROM chat_messages WHERE id = ?").param(id)
            .query(String::class.java).optional().orElse(null)

    fun add(id: String, userId: String, message: String, sentAt: Instant) {
        jdbc.sql("INSERT INTO chat_messages (id, user_id, message, sent_at) VALUES (?, ?, ?, ?)")
            .params(id, userId, message, sentAt.atOffset(ZoneOffset.UTC)).update()
    }

    fun delete(id: String) {
        jdbc.sql("DELETE FROM chat_messages WHERE id = ?").param(id).update()
    }

    fun deleteBefore(time: Instant) {
        jdbc.sql("DELETE FROM chat_messages WHERE sent_at < ?").param(time.atOffset(ZoneOffset.UTC)).update()
    }
}
