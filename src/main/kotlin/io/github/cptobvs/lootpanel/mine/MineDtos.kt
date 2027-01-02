package io.github.cptobvs.lootpanel.mine

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min

private const val MAX_HITS = 10_000L
private const val MAX_AT_ONCE = 1_000L
private const val MAX_COINS = 1_000L

data class DigRequest(
    @field:Min(0) @field:Max(MAX_HITS) val hits: Int,
)

data class HelperRequest(
    val helper: MineHelper,
    @field:Min(1) @field:Max(MAX_AT_ONCE) val count: Int,
)

data class SharedDigRequest(
    @field:Min(1) @field:Max(MAX_COINS) val coins: Long,
)

data class PerkRequest(val perk: MinePerk)

data class TalentRequest(val helper: MineHelper)

data class ChestRequest(val all: Boolean)

data class GoalRequest(val goal: MineGoal)

/**
 * @property depth the thing to break now
 * @property progress damage to it
 * @property targets this one and those behind it, so that the game goes on without a connection
 * @property critical how many times a critical hit counts
 * @property hitPower damage and gold of one hit
 * @property combo every how many hits one is critical
 * @property comboHits how many of them are done
 * @property dropInSeconds when the next drop comes down, negative if it is there
 * @property stars those that are not spent yet
 * @property starsNow how many moving on would bring, 0 while it is too early
 * @property exitDepth from where on the user can move on
 * @property crew how many helpers would come along
 * @property starsSinceCoin how many stars have come since the last of them brought one
 * @property starsToNextCoin how many more stars bring another coin an hour
 * @property coinsAfterMove how many coins an hour there would be after moving on now
 * @property record how far the user came in the deepest mine
 * @property factors what makes the helpers faster
 * @property toolLevel how often the last tool was improved
 * @property chests how many of them are still closed
 * @property nextTeam how many of every kind make all helpers faster again
 * @property bots how many bots of the user make the helpers faster
 * @property coins the balance
 * @property coinsPerHour what the mine adds to it, also while the user is away
 * @property coinsWaitHours how long its coins wait for the user
 * @property away what the helpers did since the last visit, null after a short time
 */
data class MineResponse(
    val gold: Double,
    val perSecond: Double,
    val hitPower: Double,
    val depth: Int,
    val progress: Double,
    val targets: List<MineTargetResponse>,
    val critical: Int,
    val combo: Int,
    val comboHits: Int,
    val dropInSeconds: Double,
    val tool: MineTool,
    val toolLevel: Int,
    val nextTool: NextTool,
    val helpers: List<HelperResponse>,
    val relics: List<RelicResponse>,
    val chests: Int,
    val goals: List<GoalResponse>,
    val stars: Int,
    val starsEarned: Int,
    val starsNow: Int,
    val exitDepth: Int,
    val crew: Int,
    val starsSinceCoin: Int,
    val starsToNextCoin: Int,
    val coinsAfterMove: Int,
    val steam: MineSteam,
    val perks: List<PerkResponse>,
    val record: Int,
    val rewards: List<MineRewardResponse>,
    val stats: MineStats,
    val factors: MineFactors,
    val nextTeam: Int,
    val bots: Int,
    val coins: Long,
    val coinsPerHour: Int,
    val coinParts: MineCoinParts,
    val coinsWaitHours: Int,
    val finds: MineFinds,
    val away: AwayResponse?,
    val best: List<MineScore>,
    val shared: SharedShaftResponse,
)

/**
 * What all users dig together.
 *
 * @property goal how many metres this layer has
 * @property own how many of them are from this user
 * @property coins what each helper gets for the layer, next to [stars]
 * @property others how many others are hitting right now. Then everything that somebody breaks counts [together] times.
 * @property finished how many layers the user has just been rewarded for
 */
data class SharedShaftResponse(
    val layer: Int,
    val metres: Long,
    val goal: Long,
    val own: Long,
    val helpers: List<ShaftHelper>,
    val coins: Long,
    val stars: Int,
    val others: Int,
    val together: Int,
    val finished: Int,
)

/**
 * @property hardness how much damage breaks it
 * @property gold what is inside, on top of the gold of the hits
 * @property boss whether it is harder and has more
 */
data class MineTargetResponse(val hardness: Double, val gold: Double, val boss: Boolean)

/**
 * The helpers join in for some hits.
 *
 * @property hits how many are left, 0 while it is off
 * @property most how many there are after the start
 * @property gold what the helpers add to each of them
 * @property inSeconds when it can start again, negative if it can
 */
data class MineSteam(val hits: Int, val most: Int, val gold: Double, val inSeconds: Double)

/** What the coins an hour consist of. */
data class MineCoinParts(val base: Int, val stars: Int, val raise: Int)

/**
 * Coins for drops and bosses.
 *
 * @property coins for each of them
 * @property left how many there still are today
 * @property limit how many there are in a day
 */
data class MineFinds(val coins: Long, val left: Long, val limit: Long)

/** @property level 0 for another tool, otherwise the next level of the last one */
data class NextTool(val tool: MineTool, val level: Int, val price: Double)

data class RelicResponse(val relic: MineRelic, val level: Int)

/**
 * @property step how many [steps] are paid
 * @property needed for the next one, null after the last
 * @property coins what the next step brings
 */
data class GoalResponse(
    val goal: MineGoal,
    val step: Int,
    val steps: Int,
    val reached: Long,
    val needed: Long?,
    val coins: Long,
)

/**
 * @property gain how much more gold a second one more of them brings, and [gainOfTen] ten more
 * @property nextMilestone at how many they work twice as fast
 * @property talent the level of what they have learned
 * @property rank how often they have got twice as fast since the last level
 * @property talentPrice in gold, for the next level or rank
 */
data class HelperResponse(
    val helper: MineHelper,
    val count: Int,
    val price: Double,
    val priceOfTen: Double,
    val perSecond: Double,
    val gain: Double,
    val gainOfTen: Double,
    val nextMilestone: Int,
    val talent: Int,
    val rank: Int,
    val talentPrice: Double,
)

/**
 * @property price in stars, null at the highest level
 * @property open whether the user has what comes before it
 */
data class PerkResponse(
    val perk: MinePerk,
    val branch: MineBranch,
    val level: Int,
    val levels: Int,
    val price: Int?,
    val open: Boolean,
)

data class MineRewardResponse(val reward: MineReward, val depth: Int, val coins: Long)

/** [stars], [mines] and [goals] also count for hits. */
data class MineFactors(
    val stars: Double,
    val mines: Double,
    val nextMine: Double,
    val bots: Double,
    val training: Double,
    val team: Double,
    val goals: Double,
    val relics: Double,
)

data class AwayResponse(val gold: Double, val coins: Long)

/** The deepest mine of a user. */
data class MineScore(val username: String, val flair: Flair?, val nameColor: NameColor?, val depth: Int)
