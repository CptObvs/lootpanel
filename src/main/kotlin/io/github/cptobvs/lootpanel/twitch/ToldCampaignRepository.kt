package io.github.cptobvs.lootpanel.twitch

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/** The campaigns of games without a link to Twitch that the owner of a bot was told about. */
@Repository
class ToldCampaignRepository(private val jdbc: JdbcClient) {
    /** False if the owner knows already. */
    fun add(instanceId: String, campaignId: String): Boolean =
        jdbc.sql("INSERT INTO told_campaigns (instance_id, campaign_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
            .params(instanceId, campaignId).update() > 0
}
