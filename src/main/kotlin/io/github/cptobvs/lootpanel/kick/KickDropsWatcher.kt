package io.github.cptobvs.lootpanel.kick

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.console.ConsoleService
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.results.ClaimedDrop
import io.github.cptobvs.lootpanel.results.ClaimedDropRepository
import org.springframework.stereotype.Component
import java.time.DateTimeException
import java.time.Instant

/** Stores the drops that a Kick miner has claimed, which it only tells in its output. */
@Component
class KickDropsWatcher(
    private val console: ConsoleService,
    private val campaigns: KickCampaigns,
    private val drops: ClaimedDropRepository,
) : InstanceWatcher {
    override val types = setOf(BotType.KICK_DROPS)

    override fun check(instance: Instance) {
        val claims = console.recentLines(instance, RECENT_LINES).mapNotNull(CLAIM::matchEntire)
        if (claims.isEmpty()) return
        val known = campaigns.read(instance.id)
        claims.mapNotNull { toDrop(it, known) }.forEach { drops.add(instance.id, it) }
    }

    private fun toDrop(claim: MatchResult, campaigns: List<KickCampaign>): ClaimedDrop? {
        val (time, text) = claim.destructured
        val claimedAt = try {
            Instant.parse(time)
        } catch (_: DateTimeException) {
            return null
        }
        // Names may contain the separator, so those of the campaigns count.
        val campaign = campaigns.firstOrNull { it.rewards.any { reward -> text == "$reward$SEPARATOR${it.name}" } }
        val name = campaign?.name ?: text.substringAfterLast(SEPARATOR)
        return ClaimedDrop(campaign?.game.orEmpty(), text.removeSuffix("$SEPARATOR$name"), name, claimedAt)
    }

    private companion object {
        const val RECENT_LINES = 200
        const val SEPARATOR = " from "
        val CLAIM = Regex("""(\S+) INFO \[kick] Claimed (.+ from .+) (?:automatically|manually)""")
    }
}
