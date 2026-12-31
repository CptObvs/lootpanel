package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.text
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.instance.PerRun
import io.github.cptobvs.lootpanel.instance.UnlinkedGames
import io.github.cptobvs.lootpanel.notification.GamesNotLinked
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.results.DropRecorder
import io.github.cptobvs.lootpanel.results.claimedDrops
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.util.unit.DataSize
import tools.jackson.databind.JsonNode
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Reports what a drops miner has claimed, and chosen games that bring nothing because their account is not linked.
 * The list of drops in the web app still comes from the file of the miner, which also exists while it is stopped.
 */
@Component
class DropsWatcher(
    private val miner: DropsMinerClient,
    private val recorder: DropRecorder,
    private val unlinkedGames: UnlinkedGames,
    private val told: ToldCampaignRepository,
    private val updates: InstanceUpdates,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : InstanceWatcher {
    override val types = setOf(BotType.TWITCH_DROPS)

    private val nextCheck = PerRun<Instant>()

    private data class Campaign(val id: String, val game: String)

    override fun check(instance: Instance) {
        val now = clock.instant()
        if (nextCheck[instance]?.isAfter(now) == true) return
        nextCheck.update(instance, now + INTERVAL)

        miner.get(instance, "history?limit=$MAX_DROPS", SMALL)?.let {
            recorder.record(instance, it.claimedDrops().take(MAX_DROPS))
        }
        findUnlinked(instance)?.let { report(instance, it) }
    }

    /** Null if the miner does not tell. */
    private fun findUnlinked(instance: Instance): List<Campaign>? {
        // The other settings are none of LootPanel's business.
        val chosen = miner.get(instance, "settings", SMALL)?.path("games_to_watch")
            ?.mapNotNull { it.stringValueOpt().orElse(null)?.lowercase() }?.toSet() ?: return null
        if (chosen.isEmpty()) return emptyList()
        return miner.get(instance, "campaigns", LARGE)?.path("campaigns")
            ?.filter { it.text("game_name")?.lowercase() in chosen && bringsNothing(it) }
            ?.mapNotNull(::toCampaign)?.distinctBy(Campaign::game)?.take(MAX_GAMES)
    }

    /** Twitch gives badges and emotes to everyone. */
    private fun bringsNothing(campaign: JsonNode) = campaign.path("active").asBoolean(false) &&
        !campaign.path("linked").asBoolean(true) &&
        campaign.path("drops").any { drop ->
            !drop.path("is_claimed").asBoolean(false) &&
                !drop.path("is_ignored").asBoolean(false) &&
                drop.path("benefits").any { it.text("type") !in FOR_EVERYONE }
        }

    private fun toCampaign(entry: JsonNode): Campaign? {
        val id = entry.text("id")?.takeIf(CAMPAIGN_ID::matches) ?: return null
        val game = entry.text("game_name")?.replace("\u0000", "")?.take(MAX_LENGTH) ?: return null
        return Campaign(id, game)
    }

    private fun report(instance: Instance, campaigns: List<Campaign>) {
        val changed = unlinkedGames.update(instance, campaigns.map(Campaign::game).takeIf { it.isNotEmpty() })
        if (changed && !updates.publish(instance)) return
        val news = campaigns.filter { told.add(instance.id, it.id) }
        if (news.isNotEmpty()) {
            val notification = GamesNotLinked(news.map(Campaign::game))
            events.publishEvent(UserNotification(instance.userId, notification, instance.id))
        }
    }

    private companion object {
        val INTERVAL: Duration = Duration.ofMinutes(5)
        const val MAX_DROPS = 100
        const val MAX_GAMES = 5
        const val MAX_LENGTH = 100
        val SMALL: DataSize = DataSize.ofMegabytes(1)

        /** All campaigns of Twitch with all their rewards. */
        val LARGE: DataSize = DataSize.ofMegabytes(8)
        val CAMPAIGN_ID = Regex("[A-Za-z0-9-]{1,64}")
        val FOR_EVERYONE = setOf("BADGE", "EMOTE")
    }
}
