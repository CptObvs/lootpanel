package io.github.cptobvs.lootpanel.mine

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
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
    UFO("ufo", 400_000_000.0, 45_000.0),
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

/** The branches of the skill tree. */
enum class MineBranch(
    @get:JsonValue override val value: String,
) : NamedValue {
    HAND("hand"),
    HELPERS("helpers"),
    LUCK("luck"),
    BOTS("bots"),
}

/**
 * The skill tree: what stars buy. It stays in every later mine.
 *
 * @property prices in stars, one for each level. Raising them later would put users into debt.
 * @property needs what the user has to have first
 */
enum class MinePerk(
    @get:JsonValue override val value: String,
    val branch: MineBranch,
    val prices: List<Int>,
    val needs: MinePerk? = null,
) : NamedValue {
    /** The hand gets a larger share of what the helpers do. */
    STRENGTH("strength", MineBranch.HAND, listOf(1, 2, 4, 6, 9)),

    /** Critical hits come more often. */
    COMBO("combo", MineBranch.HAND, listOf(1, 2, 4, 6, 9), STRENGTH),

    /** Critical hits count more. */
    FURY("fury", MineBranch.HAND, listOf(5, 10, 18), COMBO),

    /** A new mine starts with a better tool. */
    HEIRLOOM("heirloom", MineBranch.HAND, listOf(5, 10, 18), FURY),

    /** Helpers are faster. */
    TRAINING("training", MineBranch.HELPERS, listOf(1, 2, 4, 6, 9)),

    /** Helpers work longer while the user is away. */
    NIGHT("night", MineBranch.HELPERS, listOf(1, 2, 4, 6, 9), TRAINING),

    /** Helpers cost less. */
    BARGAIN("bargain", MineBranch.HELPERS, listOf(2, 4, 7, 10, 14), NIGHT),

    /** Drops contain more. */
    MAGNET("magnet", MineBranch.LUCK, listOf(1, 2, 4, 6, 9)),

    /** Drops come more often. */
    LOOKOUT("lookout", MineBranch.LUCK, listOf(2, 4, 7), MAGNET),

    /** Chests contain more. */
    TREASURE("treasure", MineBranch.LUCK, listOf(2, 4, 7, 10), LOOKOUT),

    /** Moving on brings more stars. */
    STARGAZER("stargazer", MineBranch.LUCK, listOf(5, 10, 18), TREASURE),

    /** Real bots make the helpers even faster. */
    TEAM("team", MineBranch.BOTS, listOf(1, 2, 4, 6, 9)),

    /** The pinned bot earns more coins. */
    PARTNER("partner", MineBranch.BOTS, listOf(5, 10, 18), TEAM),
}

/** What the user gets once, outside of the mine, for opening the chest [chest]. */
enum class MineReward(
    @get:JsonValue override val value: String,
    val chest: Int,
    val coins: Long = 0,
    val shields: Int = 0,
    val flair: Flair? = null,
    val nameColor: NameColor? = null,
) : NamedValue {
    PURSE("purse", 10, coins = 100),
    PICKAXE("pickaxe", 15, flair = Flair.PICKAXE),
    SHIELD("shield", 20, shields = 1),
    EMBER("ember", 25, nameColor = NameColor.EMBER),
    SACK("sack", 30, coins = 300),
    LASER("laser", 40, flair = Flair.LASER),
    AURORA("aurora", 50, nameColor = NameColor.AURORA),
    UFO("ufo", 60, flair = Flair.UFO),
}

/** Of all mines together, just to look at. */
data class MineStats(
    val gold: Double = 0.0,
    val hits: Long = 0,
    val criticals: Long = 0,
    val drops: Int = 0,
    val chests: Int = 0,
    val mines: Int = 1,
)

/**
 * @property progress damage to the current chest
 * @property stars all that were ever earned, also those already spent
 * @property record the last chest of the deepest mine that is open
 * @property settledAt until when the work of the helpers is counted
 * @property dugAt until when the time of the hand is used up by its hits
 * @property dropAt when the next drop comes down
 * @property coinsAt until when its coins are paid, null in states from before 1.7.0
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
    val record: Int = 0,
    val stats: MineStats = MineStats(),
    val coinsAt: Instant? = null,
) {
    fun count(helper: MineHelper) = helpers[helper] ?: 0

    fun level(perk: MinePerk) = perks[perk] ?: 0
}

/**
 * The rules of the mine. Chance only decides when a drop comes.
 *
 * Gold is not coins: it only counts in the mine and grows without a limit. What lasts is how many coins the mine brings.
 */
object Mine {
    const val MAX_BOTS = 5

    /** From this chest on, the user can move on to a new mine. */
    const val EXIT_DEPTH = 25

    /** A drop stays a little longer here than on the screen, because its answer needs time. */
    val DROP_STAYS: Duration = Duration.ofSeconds(20)
    private val DROP_PAUSE = 90L..240L

    private const val FIRST_CHEST = 15.0
    private const val CHEST_GROWTH = 1.6

    /** Behind the exit it gets harder, so that there is always something left to reach. */
    private const val DEEP_GROWTH = 2.0
    private const val CHEST_GOLD = 0.5
    private const val TREASURE_BONUS = 0.15

    /** Every tenth chest is a vault: harder, with more gold, and with stars the first time. */
    const val VAULT_EVERY = 10
    private const val VAULT_HARDNESS = 3
    private const val VAULT_GOLD = 1.0

    /** Every hour, and one more for each vault that was ever open. */
    private const val COINS_PER_HOUR = 3

    /** For so long, coins wait for the user. */
    private val COINS_WAIT: Duration = Duration.ofDays(1)
    private const val PRICE_GROWTH = 1.15
    private val MILESTONES = listOf(10, 25, 50, 100, 150, 200)
    private const val STAR_BONUS = 0.05
    private const val BOT_BONUS = 0.1
    private const val TEAM_BONUS = 0.02
    private const val TRAINING_BONUS = 0.1
    private const val BARGAIN = 0.97
    private const val EXIT_STARS = 3
    private const val CHESTS_PER_STAR = 2

    private const val TOOL_SHARE = 0.01
    private const val STRENGTH_SHARE = 0.02
    private const val CRITICAL = 10
    private const val FURY = 5
    private const val COMBO = 20
    private const val COMBO_STEP = 2

    private const val DROP_SECONDS = 60
    private const val DROP_HITS = 25
    private const val MAGNET_BONUS = 0.5
    private const val LOOKOUT_BONUS = 0.15

    private val VEIN: Duration = Duration.ofHours(2)
    private val AWAY: Duration = Duration.ofHours(4)

    /** Shorter than fingers need, but longer than most programs that click. */
    private val HIT_TAKES: Duration = Duration.ofMillis(60)

    /** Hits are reported together, and late when the phone was offline. */
    private val HAND_WAITS: Duration = Duration.ofHours(1)

    fun isVault(depth: Int) = depth % VAULT_EVERY == 0

    fun hardness(depth: Int): Double {
        val usual = FIRST_CHEST * CHEST_GROWTH.pow(minOf(depth, EXIT_DEPTH) - 1) *
            DEEP_GROWTH.pow(maxOf(depth - EXIT_DEPTH, 0))
        return if (isVault(depth)) usual * VAULT_HARDNESS else usual
    }

    /** What an open chest contains on top of the gold of the hits. */
    fun chestGold(state: MineState, depth: Int) = hardness(depth) *
        ((if (isVault(depth)) VAULT_GOLD else CHEST_GOLD) + TREASURE_BONUS * state.level(MinePerk.TREASURE))

    /** For opening all vaults up to this chest for the first time. The first one brings a star, the next one two. */
    private fun vaultStars(chest: Int) = (chest / VAULT_EVERY).let { it * (it + 1) / 2 }

    /** @param bots how many real bots of the user are on, they cheer up the helpers */
    fun perSecond(state: MineState, helper: MineHelper, bots: Int): Double {
        val count = state.count(helper)
        return count * helper.power * 2.0.pow(MILESTONES.count { count >= it }) * starFactor(state) *
            botFactor(state, bots) * trainingFactor(state)
    }

    fun perSecond(state: MineState, bots: Int) = MineHelper.entries.sumOf { perSecond(state, it, bots) }

    fun hitPower(state: MineState, bots: Int) = state.tool.power * starFactor(state) + perSecond(state, bots) *
        (TOOL_SHARE * state.tool.ordinal + STRENGTH_SHARE * state.level(MinePerk.STRENGTH))

    /** For hits and helpers. */
    fun starFactor(state: MineState) = 1 + STAR_BONUS * state.stars

    /** Only for helpers, as is the next one. */
    fun botFactor(state: MineState, bots: Int) =
        1 + (BOT_BONUS + TEAM_BONUS * state.level(MinePerk.TEAM)) * bots.coerceAtMost(MAX_BOTS)

    fun trainingFactor(state: MineState) = 1 + TRAINING_BONUS * state.level(MinePerk.TRAINING)

    /** How many times a critical hit counts. */
    fun critical(state: MineState) = CRITICAL + FURY * state.level(MinePerk.FURY)

    /** Every how many hits one is critical. */
    fun combo(state: MineState) = COMBO - COMBO_STEP * state.level(MinePerk.COMBO)

    fun nextMilestone(count: Int) = MILESTONES.find { it > count }

    fun price(state: MineState, helper: MineHelper, count: Int): Double =
        helper.price * BARGAIN.pow(state.level(MinePerk.BARGAIN)) *
            PRICE_GROWTH.pow(state.count(helper)) * (PRICE_GROWTH.pow(count) - 1) / (PRICE_GROWTH - 1)

    fun perkPrice(state: MineState, perk: MinePerk): Int? = perk.prices.getOrNull(state.level(perk))

    fun isOpen(state: MineState, perk: MinePerk) = perk.needs == null || state.level(perk.needs) > 0

    fun freeStars(state: MineState) =
        state.stars - state.perks.entries.sumOf { (perk, level) -> perk.prices.take(level).sum() }

    /** How many stars moving on would bring now. */
    fun starsNow(state: MineState) = if (state.depth < EXIT_DEPTH) {
        0
    } else {
        EXIT_STARS + (state.depth - EXIT_DEPTH) / CHESTS_PER_STAR + state.level(MinePerk.STARGAZER)
    }

    /** How long to wait for the next drop, in seconds. */
    fun dropPause(state: MineState): Long =
        (DROP_PAUSE.random() * (1 - LOOKOUT_BONUS * state.level(MinePerk.LOOKOUT))).toLong()

    /** Everything the helpers have done until [now]. */
    fun settle(state: MineState, now: Instant, bots: Int): MineState {
        val time = Duration.between(state.settledAt, now).coerceIn(Duration.ZERO, away(state))
        return work(state, perSecond(state, bots) * time.toMillis() / 1000.0)
            .copy(settledAt = maxOf(state.settledAt, now))
    }

    fun coinsPerHour(state: MineState) = COINS_PER_HOUR + state.record / VAULT_EVERY

    /** How many coins the mine has brought until [now]. What is left of the hour counts for the next one. */
    fun collectCoins(state: MineState, now: Instant): Pair<MineState, Long> {
        val from = maxOf(state.coinsAt ?: now, now - COINS_WAIT)
        val takes = Duration.ofHours(1).dividedBy(coinsPerHour(state).toLong())
        val coins = Duration.between(from, now).dividedBy(takes).coerceAtLeast(0)
        return state.copy(coinsAt = from + takes.multipliedBy(coins)) to coins
    }

    /** How long the helpers work on their own. */
    fun away(state: MineState): Duration = AWAY.multipliedBy(1L + state.level(MinePerk.NIGHT))

    /** Counts only as many [hits] as a hand can do in the time that is left. */
    fun dig(state: MineState, hits: Int, now: Instant, bots: Int): MineState {
        val from = maxOf(state.dugAt, now - HAND_WAITS)
        val real = Duration.between(from, now).dividedBy(HIT_TAKES).toInt().coerceIn(0, hits)
        val combo = combo(state)
        val critical = (state.hits + real) / combo - state.hits / combo
        val damage = (real + critical * (critical(state) - 1)) * hitPower(state, bots)
        val worked = work(state, damage)
        return worked.copy(
            hits = state.hits + real,
            dugAt = from + HIT_TAKES.multipliedBy(real.toLong()),
            stats = worked.stats.copy(hits = state.stats.hits + real, criticals = state.stats.criticals + critical),
        )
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
            gold += chestGold(state, depth)
            depth++
        }
        return reach(state, depth - 1).copy(
            gold = gold,
            progress = progress,
            depth = depth,
            stats = state.stats.copy(
                gold = state.stats.gold + gold - state.gold,
                chests = state.stats.chests + depth - state.depth,
            ),
        )
    }

    /** Pays the stars for vaults that are open for the first time. */
    fun reach(state: MineState, chest: Int): MineState {
        val record = maxOf(state.record, chest)
        return state.copy(record = record, stars = state.stars + vaultStars(record) - vaultStars(state.record))
    }

    /** A new mine. Stars and perks stay. */
    fun moveOn(state: MineState) = MineState(
        settledAt = state.settledAt,
        dugAt = state.dugAt,
        dropAt = state.dropAt,
        tool = MineTool.entries[state.level(MinePerk.HEIRLOOM)],
        stars = state.stars + starsNow(state),
        perks = state.perks,
        record = state.record,
        coinsAt = state.coinsAt,
        stats = state.stats.copy(mines = state.stats.mines + 1),
    )
}
