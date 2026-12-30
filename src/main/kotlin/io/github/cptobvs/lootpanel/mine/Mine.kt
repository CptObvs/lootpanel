package io.github.cptobvs.lootpanel.mine

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import java.time.Duration
import java.time.Instant
import kotlin.math.pow

/** Work without a hand. The first of the next kind costs about ten times as much. */
enum class MineHelper(
    @get:JsonValue override val value: String,
    val price: Double,
    val power: Double,
) : NamedValue {
    MOLE("mole", 15.0, 0.3),
    ROBOT("robot", 200.0, 2.2),
    BAT("bat", 3_000.0, 15.0),
    CART("cart", 50_000.0, 100.0),
    GOLEM("golem", 900_000.0, 720.0),
    DRAGON("dragon", 18_000_000.0, 5_500.0),
}

/** The path of the hand, one after the other. */
enum class MineTool(
    @get:JsonValue override val value: String,
    val price: Double,
    val power: Double,
) : NamedValue {
    FIST("fist", 0.0, 1.0),
    SHOVEL("shovel", 100.0, 2.0),
    PICKAXE("pickaxe", 1_800.0, 8.0),
    HAMMER("hammer", 32_000.0, 40.0),
    DRILL("drill", 600_000.0, 230.0),
    DYNAMITE("dynamite", 12_000_000.0, 1_500.0),
    LASER("laser", 250_000_000.0, 10_000.0),
    ;

    val next get() = entries.getOrNull(ordinal + 1)
}

/** What stars buy. It stays in every later mine. */
enum class MinePerk(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** The hand gets a larger share of what the helpers do. */
    STRENGTH("strength"),

    /** Critical hits come more often. */
    COMBO("combo"),

    /** Helpers work longer while the user is away. */
    NIGHT("night"),

    /** Drops contain more. */
    MAGNET("magnet"),
}

/**
 * @property progress damage to the current chest
 * @property stars all that were ever earned, also those already spent
 * @property settledAt until when the work of the helpers is counted
 * @property dugAt until when the time of the hand is used up by its hits
 * @property dropAt when the next drop comes down
 */
data class MineState(
    val settledAt: Instant,
    val dugAt: Instant,
    val dropAt: Instant,
    val gold: Double = 0.0,
    val depth: Int = 1,
    val progress: Double = 0.0,
    val hits: Long = 0,
    val tool: MineTool = MineTool.FIST,
    val helpers: Map<MineHelper, Int> = emptyMap(),
    val stars: Int = 0,
    val perks: Map<MinePerk, Int> = emptyMap(),
) {
    fun count(helper: MineHelper) = helpers[helper] ?: 0

    fun level(perk: MinePerk) = perks[perk] ?: 0
}

/**
 * The rules of the treasure mine, without time or chance of their own.
 *
 * Gold is not coins: it only counts in the mine and grows without a limit.
 */
object Mine {
    const val PERK_LEVELS = 5
    const val MAX_BOTS = 5

    /** From this chest on, the user can move on to a new mine. */
    const val EXIT_DEPTH = 25

    /** A drop stays a little longer here than on the screen, because its answer needs time. */
    val DROP_STAYS: Duration = Duration.ofSeconds(20)
    val DROP_PAUSE: LongRange = 90L..240L

    private const val FIRST_CHEST = 15.0
    private const val CHEST_GROWTH = 1.6
    private const val CHEST_GOLD = 0.5
    private const val PRICE_GROWTH = 1.15
    private val MILESTONES = listOf(10, 25, 50, 100)
    private const val STAR_BONUS = 0.05
    private const val BOT_BONUS = 0.1
    private const val STARS_START = 22
    private val PERK_PRICES = listOf(1, 2, 4, 6, 9)

    private const val TOOL_SHARE = 0.01
    private const val STRENGTH_SHARE = 0.02
    private const val CRITICAL = 10
    private const val COMBO = 20
    private const val COMBO_STEP = 2

    private const val DROP_SECONDS = 60
    private const val DROP_HITS = 25
    private const val MAGNET_BONUS = 0.5

    private val VEIN: Duration = Duration.ofHours(2)
    private val AWAY: Duration = Duration.ofHours(4)

    /** Shorter than fingers need, but longer than most programs that click. */
    private val HIT_TAKES: Duration = Duration.ofMillis(60)

    /** Hits are reported together, sometimes late. */
    private val HAND_WAITS: Duration = Duration.ofMinutes(1)

    fun hardness(depth: Int) = FIRST_CHEST * CHEST_GROWTH.pow(depth - 1)

    /** @param bots how many real bots of the user are on, they cheer up the helpers */
    fun perSecond(state: MineState, helper: MineHelper, bots: Int): Double {
        val count = state.count(helper)
        return count * helper.power * 2.0.pow(MILESTONES.count { count >= it }) * bonus(state) *
            (1 + BOT_BONUS * bots.coerceAtMost(MAX_BOTS))
    }

    fun perSecond(state: MineState, bots: Int) = MineHelper.entries.sumOf { perSecond(state, it, bots) }

    fun hitPower(state: MineState, bots: Int) = state.tool.power * bonus(state) + perSecond(state, bots) *
        (TOOL_SHARE * state.tool.ordinal + STRENGTH_SHARE * state.level(MinePerk.STRENGTH))

    private fun bonus(state: MineState) = 1 + STAR_BONUS * state.stars

    /** Every how many hits one counts ten times. */
    fun combo(state: MineState) = COMBO - COMBO_STEP * state.level(MinePerk.COMBO)

    fun nextMilestone(count: Int) = MILESTONES.find { it > count }

    fun price(state: MineState, helper: MineHelper, count: Int): Double = helper.price *
        PRICE_GROWTH.pow(state.count(helper)) * (PRICE_GROWTH.pow(count) - 1) / (PRICE_GROWTH - 1)

    fun perkPrice(state: MineState, perk: MinePerk): Int? = PERK_PRICES.getOrNull(state.level(perk))

    fun freeStars(state: MineState) = state.stars - state.perks.values.sumOf { PERK_PRICES.take(it).sum() }

    /** How many stars moving on would bring now. */
    fun starsFor(depth: Int) = if (depth < EXIT_DEPTH) 0 else depth - STARS_START

    /** Everything the helpers have done until [now]. */
    fun settle(state: MineState, now: Instant, bots: Int): MineState {
        val time = Duration.between(state.settledAt, now).coerceIn(Duration.ZERO, away(state))
        return work(state, perSecond(state, bots) * time.toMillis() / 1000.0)
            .copy(settledAt = maxOf(state.settledAt, now))
    }

    /** How long the helpers work on their own. */
    fun away(state: MineState): Duration = AWAY.multipliedBy(1L + state.level(MinePerk.NIGHT))

    /** Counts only as many [hits] as a hand can do in the time that is left. */
    fun dig(state: MineState, hits: Int, now: Instant, bots: Int): MineState {
        val from = maxOf(state.dugAt, now - HAND_WAITS)
        val real = Duration.between(from, now).dividedBy(HIT_TAKES).toInt().coerceIn(0, hits)
        val combo = combo(state)
        val critical = (state.hits + real) / combo - state.hits / combo
        val damage = (real + critical * (CRITICAL - 1)) * hitPower(state, bots)
        return work(state, damage).copy(hits = state.hits + real, dugAt = from + HIT_TAKES.multipliedBy(real.toLong()))
    }

    /** Work of the helpers for some hours, at once. */
    fun veinGold(state: MineState, bots: Int) = perSecond(state, bots) * VEIN.toSeconds()

    fun dropGold(state: MineState, bots: Int) = (1 + MAGNET_BONUS * state.level(MinePerk.MAGNET)) *
        (DROP_SECONDS * perSecond(state, bots) + DROP_HITS * hitPower(state, bots))

    /** All damage is gold, and an open chest contains some more. */
    private fun work(state: MineState, damage: Double): MineState {
        var gold = state.gold + damage
        var progress = state.progress + damage
        var depth = state.depth
        while (progress >= hardness(depth)) {
            progress -= hardness(depth)
            gold += hardness(depth) * CHEST_GOLD
            depth++
        }
        return state.copy(gold = gold, progress = progress, depth = depth)
    }

    /** A new mine. Stars and perks stay. */
    fun moveOn(state: MineState) = MineState(
        settledAt = state.settledAt,
        dugAt = state.dugAt,
        dropAt = state.dropAt,
        stars = state.stars + starsFor(state.depth),
        perks = state.perks,
    )
}
