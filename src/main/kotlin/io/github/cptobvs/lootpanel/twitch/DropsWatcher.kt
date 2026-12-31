package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.text
import io.github.cptobvs.lootpanel.instance.DropsOutlook
import io.github.cptobvs.lootpanel.instance.DropsOutlooks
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
 * Reports what a drops miner has claimed, chosen games whose account is not linked, and when there is nothing to do.
 * The list of drops in the web app still comes from the file of the miner, which also exists while it is stopped.
 */
@Component
class DropsWatcher(
    private val miner: DropsMinerClient,
    private val recorder: DropRecorder,
    private val unlinkedGames: UnlinkedGames,
    private val outlooks: DropsOutlooks,
    private val told: ToldCampaignRepository,
    private val updates: InstanceUpdates,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : InstanceWatcher {
    override val types = setOf(BotType.TWITCH_DROPS)

    private val nextCheck = PerRun<Instant>()

    /** @property isOpen whether the miner can still get something there */
    private data class Campaign(val id: String, val game: String, val isUnlinked: Boolean, val isOpen: Boolean)

    override fun check(instance: Instance) {
        val now = clock.instant()
        if (nextCheck[instance]?.isAfter(now) == true) return
        nextCheck.update(instance, now + INTERVAL)

        miner.get(instance, "history?limit=$MAX_DROPS", SMALL)?.let {
            recorder.record(instance, it.claimedDrops().take(MAX_DROPS))
        }
        // The other settings are none of LootPanel's business.
        val chosen = miner.get(instance, "settings", SMALL)?.path("games_to_watch")
            ?.mapNotNull { it.stringValue("").ifBlank { null } } ?: return
        // Without chosen games, nobody knows what the user wants.
        val campaigns = if (chosen.isEmpty()) emptyList() else findCampaigns(instance) ?: return
        val wanted = chosen.map(String::lowercase).toSet()
        val unlinked = campaigns.filter { it.isUnlinked && it.game.lowercase() in wanted }
            .distinctBy(Campaign::game).take(MAX_GAMES)
        report(instance, unlinked, outlook(chosen, wanted, unlinked, campaigns))
    }

    /** Null if the miner does not tell. */
    private fun findCampaigns(instance: Instance): List<Campaign>? =
        miner.get(instance, "campaigns", LARGE)?.path("campaigns")
            ?.filter { it.path("active").asBoolean(false) }?.mapNotNull(::toCampaign)

    private fun toCampaign(entry: JsonNode): Campaign? {
        val id = entry.text("id")?.takeIf(CAMPAIGN_ID::matches) ?: return null
        val game = entry.text("game_name")?.let(::clean) ?: return null
        val isLinked = entry.path("linked").asBoolean(true)
        val benefits = entry.path("drops")
            .filterNot { it.path("is_claimed").asBoolean(false) || it.path("is_ignored").asBoolean(false) }
            .flatMap { drop -> drop.path("benefits").mapNotNull { it.text("type").orEmpty() } }
        // Twitch gives badges and emotes to everyone.
        val (free, linkedOnly) = benefits.partition { it in FOR_EVERYONE }
        return Campaign(
            id,
            game,
            isUnlinked = !isLinked && linkedOnly.isNotEmpty(),
            isOpen = free.isNotEmpty() || (isLinked && linkedOnly.isNotEmpty()),
        )
    }

    private fun clean(name: String) = name.replace("\u0000", "").take(MAX_LENGTH)

    /** Null as long as there is something to do. Games that are not linked have their own hint. */
    private fun outlook(
        chosen: List<String>,
        wanted: Set<String>,
        unlinked: List<Campaign>,
        campaigns: List<Campaign>,
    ): DropsOutlook? {
        val open = campaigns.filter { it.isOpen }.map(Campaign::game).distinct()
        val waiting = chosen.filter { game -> unlinked.none { it.game.equals(game, ignoreCase = true) } }
        if (waiting.isEmpty() || open.any { it.lowercase() in wanted }) return null
        return DropsOutlook(waiting.map(::clean).take(MAX_GAMES), open.take(MAX_GAMES))
    }

    private fun report(instance: Instance, unlinked: List<Campaign>, outlook: DropsOutlook?) {
        val hasNewGames = unlinkedGames.update(instance, unlinked.map(Campaign::game).takeIf { it.isNotEmpty() })
        val hasNewOutlook = outlooks.update(instance, outlook)
        if ((hasNewGames || hasNewOutlook) && !updates.publish(instance)) return
        val news = unlinked.filter { told.add(instance.id, it.id) }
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
