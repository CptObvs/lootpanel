package io.github.cptobvs.lootpanel.results

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/** Remembers which codes the owner of a bot has ticked off, because the bots cannot tell, and was reminded of. */
@Repository
class RedeemedCodeRepository(private val jdbc: JdbcClient) {
    fun findAll(instanceId: String): Set<String> =
        jdbc.sql("SELECT code FROM redeemed_codes WHERE instance_id = ?")
            .param(instanceId)
            .query { row, _ -> row.getString("code") }
            .set()

    fun add(instanceId: String, code: String) {
        jdbc.sql("INSERT INTO redeemed_codes VALUES (?, ?) ON CONFLICT DO NOTHING").params(instanceId, code).update()
    }

    /** Returns false if the owner was reminded before. */
    fun addReminder(instanceId: String, code: String): Boolean =
        jdbc.sql("INSERT INTO reminded_codes VALUES (?, ?) ON CONFLICT DO NOTHING")
            .params(instanceId, code)
            .update() > 0

    fun remove(instanceId: String, code: String) {
        jdbc.sql("DELETE FROM redeemed_codes WHERE instance_id = ? AND code = ?").params(instanceId, code).update()
    }
}
