package io.github.cptobvs.lootpanel.notification

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Clock
import java.time.ZoneOffset

/** @property endpoint where the maker of the browser accepts messages for it */
data class PushSubscription(val endpoint: String, val publicKey: String, val auth: String, val language: PushLanguage)

@Repository
class PushSubscriptionRepository(private val jdbc: JdbcClient, private val clock: Clock) {
    fun findAll(userId: String): List<PushSubscription> =
        jdbc.sql("SELECT * FROM push_subscriptions WHERE user_id = ?")
            .param(userId)
            .query { row, _ ->
                PushSubscription(
                    endpoint = row.getString("endpoint"),
                    publicKey = row.getString("public_key"),
                    auth = row.getString("auth"),
                    language = PushLanguage.valueOf(row.getString("language")),
                )
            }
            .list()

    /** Replaces what is known about the browser, which may report from two tabs at once, and forgets the oldest ones of users with too many. */
    fun save(userId: String, subscription: PushSubscription) {
        delete(subscription.endpoint)
        jdbc.sql(
            """INSERT INTO push_subscriptions (endpoint, user_id, public_key, auth, language, created_at)
               VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING""",
        ).params(
            subscription.endpoint,
            userId,
            subscription.publicKey,
            subscription.auth,
            subscription.language.name,
            clock.instant().atOffset(ZoneOffset.UTC),
        ).update()
        jdbc.sql(
            """DELETE FROM push_subscriptions WHERE user_id = ? AND endpoint NOT IN
               (SELECT endpoint FROM push_subscriptions WHERE user_id = ? ORDER BY created_at DESC LIMIT $MAX_PER_USER)""",
        ).params(userId, userId).update()
    }

    fun delete(endpoint: String) {
        jdbc.sql("DELETE FROM push_subscriptions WHERE endpoint = ?").param(endpoint).update()
    }

    fun delete(userId: String, endpoint: String) {
        jdbc.sql("DELETE FROM push_subscriptions WHERE user_id = ? AND endpoint = ?").params(userId, endpoint).update()
    }

    /** For a new password, which logs the user out everywhere. */
    fun deleteAll(userId: String) {
        jdbc.sql("DELETE FROM push_subscriptions WHERE user_id = ?").param(userId).update()
    }

    private companion object {
        const val MAX_PER_USER = 10
    }
}
