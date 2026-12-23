package io.github.cptobvs.lootpanel.results

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/** Remembers which codes the owner of a bot has ticked off. The bots cannot tell. */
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

    fun remove(instanceId: String, code: String) {
        jdbc.sql("DELETE FROM redeemed_codes WHERE instance_id = ? AND code = ?").params(instanceId, code).update()
    }
}
