package io.github.cptobvs.lootpanel.mine

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min

private const val MAX_HITS = 1_000L
private const val MAX_AT_ONCE = 10L

data class DigRequest(
    @field:Min(0) @field:Max(MAX_HITS) val hits: Int,
)

data class HelperRequest(
    val helper: MineHelper,
    @field:Min(1) @field:Max(MAX_AT_ONCE) val count: Int,
)

data class PerkRequest(val perk: MinePerk)

/**
 * @property hardness how much damage opens the chest
 * @property hitPower damage and gold of one hit
 * @property combo every how many hits one counts ten times
 * @property comboHits how many of them are done
 * @property dropInSeconds when the next drop comes down, negative if it is there
 * @property stars those that are not spent yet
 * @property starsNow how many moving on would bring, 0 while it is too early
 * @property bots how many bots of the user make the helpers faster
 * @property coins the balance
 * @property away what the helpers did since the last visit, null after a short time
 */
data class MineResponse(
    val gold: Double,
    val perSecond: Double,
    val hitPower: Double,
    val depth: Int,
    val progress: Double,
    val hardness: Double,
    val combo: Int,
    val comboHits: Int,
    val dropInSeconds: Double,
    val tool: MineTool,
    val nextTool: NextTool?,
    val helpers: List<HelperResponse>,
    val stars: Int,
    val starsEarned: Int,
    val starsNow: Int,
    val exitDepth: Int,
    val perks: List<PerkResponse>,
    val bots: Int,
    val coins: Long,
    val coinsToday: Long,
    val coinsPerDay: Long,
    val away: AwayResponse?,
    val best: List<MineScore>,
)

data class NextTool(val tool: MineTool, val price: Double)

/** @property nextMilestone at how many they work twice as fast, null after the last one */
data class HelperResponse(
    val helper: MineHelper,
    val count: Int,
    val price: Double,
    val priceOfTen: Double,
    val perSecond: Double,
    val nextMilestone: Int?,
)

/** @property price in stars, null at the highest level */
data class PerkResponse(val perk: MinePerk, val level: Int, val price: Int?)

data class AwayResponse(val gold: Double, val chests: Int)

/** The deepest mine of a user. */
data class MineScore(val username: String, val flair: Flair?, val nameColor: NameColor?, val depth: Int)
