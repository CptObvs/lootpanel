package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.bot.BotFiles
import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.text
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.parseInstant
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.user.CurrentUser
import org.springframework.stereotype.Service
import org.springframework.util.unit.DataSize
import tools.jackson.databind.JsonNode

@Service
class TwitchNowServiceImpl(
    private val instances: InstanceService,
    private val files: BotFiles,
    private val miner: DropsMinerClient,
) : TwitchNowService {
    override fun now(instanceId: String, user: CurrentUser): TwitchNow {
        val instance = instances.require(instanceId, user)
        return when {
            instance.status != InstanceStatus.RUNNING -> TwitchNow()
            instance.type == BotType.TWITCH_POINTS -> ofPointsMiner(instanceId)
            instance.type == BotType.TWITCH_DROPS -> ofDropsMiner(instance)
            else -> TwitchNow()
        }
    }

    override fun watch(instanceId: String, request: ChannelRequest, user: CurrentUser) {
        val instance = instances.require(instanceId, user)
        instance.requireType(BotType.TWITCH_DROPS)
        instance.requireRunning()
        val accepted = if (request.channelId == null) {
            // Refused if it already does.
            miner.post(instance, "mode/exit-manual") || !isChosen(instance)
        } else {
            miner.post(instance, "channels/select", mapOf("channel_id" to request.channelId))
        }
        if (!accepted) throw BadGatewayException("The bot cannot watch this channel")
    }

    /** From the script twitch-points.py, which writes campaigns like the drops miner. */
    private fun ofPointsMiner(instanceId: String): TwitchNow {
        val told = files.readJson(instanceId, "points.json") ?: return TwitchNow()
        val names = told.path("watching").mapNotNull { it.stringValue("").ifEmpty { null }?.let(::clean) }
        return TwitchNow(
            watching = names.take(MAX_WATCHED).map { WatchedChannel(it, id = null, game = null, viewers = null) },
            campaign = toCampaign(told.path("campaign")),
        )
    }

    private fun ofDropsMiner(instance: Instance): TwitchNow {
        val online = miner.get(instance, "channels", SMALL)?.path("channels")
            ?.filter { it.path("online").asBoolean(false) } ?: return TwitchNow()
        val watched = online.filter { it.path("watching").asBoolean(false) }.take(1)
        val others = online.filter { it.path("drops_enabled").asBoolean(false) && it !in watched }
        return TwitchNow(
            watching = watched.mapNotNull(::toChannel),
            campaign = watched.firstOrNull()?.text("game")?.let { findCampaign(instance, it) },
            channels = others.mapNotNull(::toChannel).take(MAX_CHANNELS),
            chosen = isChosen(instance),
        )
    }

    private fun isChosen(instance: Instance) =
        miner.get(instance, "status", SMALL)?.path("manual_mode")?.path("active")?.asBoolean(false) == true

    /** The miner does not say which one it means, so it is the one that is furthest. */
    private fun findCampaign(instance: Instance, game: String): DropCampaign? =
        miner.get(instance, "campaigns", DropsMinerClient.ALL_CAMPAIGNS)?.path("campaigns")
            ?.filter { it.path("active").asBoolean(false) && it.text("game_name").equals(game, ignoreCase = true) }
            ?.mapNotNull { campaign -> furthest(campaign)?.let { campaign to it } }
            ?.maxByOrNull { (_, progress) -> progress }
            ?.let { (campaign, _) -> toCampaign(campaign) }

    private fun furthest(campaign: JsonNode): Double? = campaign.path("drops")
        .filter { it.path("is_mineable").asBoolean(false) }
        .maxOfOrNull { it.path("progress").asDouble(0.0) }

    private fun toChannel(entry: JsonNode): WatchedChannel? = WatchedChannel(
        name = clean(entry.text("name") ?: return null),
        id = entry.path("id").asLong(0),
        game = entry.text("game")?.let(::clean),
        viewers = entry.path("viewers").asInt(0),
    )

    private fun toCampaign(entry: JsonNode): DropCampaign? {
        val drops = entry.path("drops").mapNotNull(::toDrop).sortedBy(DropProgress::requiredMinutes)
        if (drops.isEmpty()) return null
        return DropCampaign(
            name = clean(entry.text("name").orEmpty()),
            game = clean(entry.text("game_name").orEmpty()),
            endsAt = parseInstant(entry.text("ends_at")),
            drops = drops.take(MAX_DROPS),
        )
    }

    /** Null for drops that take a subscription instead of time. */
    private fun toDrop(entry: JsonNode): DropProgress? {
        val required = entry.path("required_minutes").asInt(0)
        if (required <= 0 || entry.path("is_ignored").asBoolean(false)) return null
        return DropProgress(
            reward = clean(entry.path("benefits").mapNotNull { it.text("name") }.joinToString()),
            minutes = entry.path("current_minutes").asInt(0).coerceIn(0, required),
            requiredMinutes = required,
            claimed = entry.path("is_claimed").asBoolean(false),
        )
    }

    private fun clean(text: String) = text.take(MAX_LENGTH)

    private companion object {
        const val MAX_WATCHED = 2
        const val MAX_CHANNELS = 20
        const val MAX_DROPS = 30
        const val MAX_LENGTH = 100
        val SMALL: DataSize = DataSize.ofMegabytes(1)
    }
}
