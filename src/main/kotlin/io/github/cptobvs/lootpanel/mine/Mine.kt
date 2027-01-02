package io.github.cptobvs.lootpanel.mine

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.log2
import kotlin.math.pow
import kotlin.random.Random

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
    ;

    /**
     * Every helper can learn something of its own. It costs gold and stays in every later mine. Behind the last level
     * of the talent there are ranks, which never end.
     */
    fun talentPrice(level: Int): Double = price * FIRST_TALENT * TALENT_GROWTH.pow(minOf(level, TALENT_LEVELS)) *
        RANK_GROWTH.pow(maxOf(level - TALENT_LEVELS, 0))

    companion object {
        const val TALENT_LEVELS = 5
        private const val FIRST_TALENT = 20
        private const val TALENT_GROWTH = 12.0
        private const val RANK_GROWTH = 100.0
    }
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

/** Lies in the chests of the bosses. Every further one of a kind makes it stronger, without an end. */
enum class MineRelic(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** Faster helpers. */
    AMULET("amulet"),

    /** Stronger hits. */
    FOSSIL("fossil"),

    /** More gold inside of things. */
    GEM("gem"),

    /** More gold in drops. */
    FEATHER("feather"),

    /** Critical hits count more. */
    SKULL("skull"),

    /** Full steam lasts longer. */
    HOURGLASS("hourglass"),
}

/**
 * What users can work on for a long time. Each reached step makes everything faster and brings coins once.
 *
 * @property steps how much it takes for each of them
 * @property reached how much there is
 */
enum class MineGoal(
    @get:JsonValue override val value: String,
    val steps: List<Long>,
    val reached: (MineState) -> Long,
) : NamedValue {
    OPENED("opened", listOf(100, 500, 1_500, 4_000, 10_000, 25_000), { it.stats.opened.toLong() }),
    BOSSES("bosses", listOf(10, 50, 150, 400, 1_000, 2_500), { it.stats.bosses.toLong() }),
    HITS("hits", listOf(500, 2_500, 10_000, 40_000, 150_000, 500_000), { it.stats.hits }),
    DROPS("drops", listOf(5, 25, 75, 200, 500, 1_200), { it.stats.drops.toLong() }),
    MINES("mines", listOf(3, 10, 20, 35, 60, 100), { it.stats.mines.toLong() }),
    DEPTH("depth", listOf(30, 60, 90, 120, 160, 200), { it.record.toLong() }),
    LEARNED("learned", listOf(5, 20, 35, 50, 70, 100), { it.talents.values.sum().toLong() }),
}

/** The branches of the skill tree. */
enum class MineBranch(
    @get:JsonValue override val value: String,
) : NamedValue {
    HAND("hand"),
    HELPERS("helpers"),
    LUCK("luck"),
    MOVING("moving"),
    COINS("coins"),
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

    /** The hand goes on hitting while the finger stays down. Only the browser needs to know. */
    STEADY("steady", MineBranch.HAND, listOf(2, 4, 7), STRENGTH),

    /** Critical hits come more often. */
    COMBO("combo", MineBranch.HAND, listOf(1, 2, 4, 6, 9), STEADY),

    /** Critical hits count more. */
    FURY("fury", MineBranch.HAND, listOf(5, 15, 40), COMBO),

    /** Helpers are faster. */
    TRAINING("training", MineBranch.HELPERS, listOf(1, 2, 4, 6, 9)),

    /** Full steam lasts longer. */
    BOILER("boiler", MineBranch.HELPERS, listOf(2, 4, 7), TRAINING),

    /** Helpers work longer while the user is away. */
    NIGHT("night", MineBranch.HELPERS, listOf(1, 2, 4, 6, 9), BOILER),

    /** Real bots make the helpers even faster. */
    TEAM("team", MineBranch.HELPERS, listOf(1, 2, 4, 6, 9), NIGHT),

    /** Drops come more often. */
    LOOKOUT("lookout", MineBranch.LUCK, listOf(1, 2, 4)),

    /** Drops contain more. */
    MAGNET("magnet", MineBranch.LUCK, listOf(1, 2, 4, 6, 9), LOOKOUT),

    /** The gold of a missed drop is not lost. */
    CATCHER("catcher", MineBranch.LUCK, listOf(5), MAGNET),

    /** More helpers come along to a new mine. */
    CREW("crew", MineBranch.MOVING, listOf(2, 4, 7)),

    /** A new mine starts deeper. */
    HEIRLOOM("heirloom", MineBranch.MOVING, listOf(5, 15, 40), CREW),

    /** Moving on brings more stars. */
    STARGAZER("stargazer", MineBranch.MOVING, listOf(5, 15, 40), HEIRLOOM),

    /** More coins every hour. */
    RAISE("raise", MineBranch.COINS, listOf(1, 3, 8, 20, 40)),

    /** Coins wait longer for the user. */
    PIGGY("piggy", MineBranch.COINS, listOf(2, 4, 7), RAISE),

    /** More coins a day from drops and bosses. */
    BOUNTY("bounty", MineBranch.COINS, listOf(3, 6, 10), PIGGY),

    /** The pinned bot earns more coins. */
    PARTNER("partner", MineBranch.COINS, listOf(5, 15, 40), BOUNTY),
}

/** What the user gets once, outside of the mine, for reaching [depth]. */
enum class MineReward(
    @get:JsonValue override val value: String,
    val depth: Int,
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
    CRATE("crate", 45, coins = 500),
    AURORA("aurora", 50, nameColor = NameColor.AURORA),
    UFO("ufo", 60, flair = Flair.UFO),
    SAFE("safe", 70, coins = 1_000),
    HOARD("hoard", 85, coins = 2_000),
    MINT("mint", 100, coins = 5_000),
    TROVE("trove", 125, coins = 7_500),
    PALACE("palace", 150, coins = 10_000),
    LEGEND("legend", 200, coins = 20_000),
}

/** Of all mines together, mostly just to look at. */
data class MineStats(
    val gold: Double = 0.0,
    val hits: Long = 0,
    val criticals: Long = 0,
    val drops: Int = 0,
    val opened: Int = 0,
    val bosses: Int = 0,
    val mines: Int = 1,
)

/**
 * @property depth the thing to break now, every tenth is a boss
 * @property progress damage to it
 * @property stars all that were ever earned, also those already spent
 * @property record how far the user came in the deepest mine
 * @property settledAt until when the work of the helpers is counted
 * @property dugAt until when the time of the hand is used up by its hits
 * @property dropAt when the next drop comes down
 * @property coinsAt until when its coins are paid
 * @property steam how many more hits the helpers join in
 * @property steamAt when there is full steam again
 * @property found coins from drops and bosses on the day [foundOn]
 * @property talents what the helpers have learned, by level. What goes beyond the talent are ranks.
 * @property toolLevel how often the last tool was improved
 * @property relics by level
 * @property chests how many were opened. Each boss has left one.
 * @property goals how many steps of each are paid
 */
data class MineState(
    val settledAt: Instant,
    val dugAt: Instant,
    val dropAt: Instant,
    val coinsAt: Instant,
    val steamAt: Instant,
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
    val steam: Int = 0,
    val found: Long = 0,
    val foundOn: LocalDate? = null,
    val talents: Map<MineHelper, Int> = emptyMap(),
    val toolLevel: Int = 0,
    val relics: Map<MineRelic, Int> = emptyMap(),
    val chests: Int = 0,
    val goals: Map<MineGoal, Int> = emptyMap(),
) {
    fun count(helper: MineHelper) = helpers[helper] ?: 0

    fun level(perk: MinePerk) = perks[perk] ?: 0

    /** The level of the talent and the rank together. */
    fun learned(helper: MineHelper) = talents[helper] ?: 0

    fun talent(helper: MineHelper) = learned(helper).coerceAtMost(MineHelper.TALENT_LEVELS)

    fun rank(helper: MineHelper) = (learned(helper) - MineHelper.TALENT_LEVELS).coerceAtLeast(0)

    fun level(relic: MineRelic) = relics[relic] ?: 0

    fun level(goal: MineGoal) = goals[goal] ?: 0

    fun closedChests() = stats.bosses - chests
}

/**
 * The rules of the mine. Chance only decides when a drop comes and what is in a chest. Every new mine makes everything stronger for good, but its
 * exit is deeper. So the way back is short, and then there is something new.
 *
 * Gold is not coins: it only counts in the mine and grows without a limit. What lasts are the stars, and each of them helps to bring more coins.
 */
object Mine {
    const val MAX_BOTS = 5

    /** Behind the second boss, the user can move on from the first mine. */
    const val EXIT_DEPTH = 21
    private const val EXIT_STEP = 3
    private const val MINE_GROWTH = 1.5

    /** A drop stays a little longer here than on the screen, because its answer needs time. */
    val DROP_STAYS: Duration = Duration.ofSeconds(20)
    private val DROP_PAUSE = 90L..240L

    private const val FIRST_HARDNESS = 15.0
    private const val GROWTH = 1.6

    /** Behind the exit it gets harder, so that there is always something left to reach. */
    private const val DEEP_GROWTH = 1.7
    private const val LOOT_GOLD = 0.5

    /** A boss is harder, has more gold, and brings stars the first time. */
    const val BOSS_EVERY = 10
    private const val BOSS_HARDNESS = 3
    private const val BOSS_GOLD = 1.0

    /**
     * Every hour, and [COINS_FOR_STARS] more each time the stars have about doubled. So every star counts, but nobody
     * gets rich by moving on all day.
     */
    const val COINS_PER_HOUR = 4
    private const val COINS_FOR_STARS = 3
    private const val FIRST_STARS = 4.0

    /** For so long, coins wait for the user. */
    private val COINS_WAIT = listOf(24L, 36L, 48L, 72L).map(Duration::ofHours)

    /** For each caught drop and each boss, up to [FOUND_A_DAY]. */
    const val FIND_COINS = 10L
    private const val FOUND_A_DAY = 100L
    private const val BOUNTY = 50L

    /** While there is full steam, every hit is also worth some seconds of all helpers. */
    private const val STEAM_HITS = 50
    private const val BOILER_HITS = 25
    private const val STEAM_SECONDS = 4
    val STEAM_PAUSE: Duration = Duration.ofMinutes(10)
    private const val CREW_SHARE = 0.1
    private const val HEIRLOOM_DEPTH = 5
    private const val PRICE_GROWTH = 1.15
    private val MILESTONES = listOf(10, 25, 50, 100, 150, 200)

    /** Behind the last milestone and the last step of the team, there is another one each time. */
    private const val NEXT_STEP = 50

    /** With so many of every kind, all helpers get faster. Keeps the cheap ones worth their gold. */
    private val TEAMS = listOf(1, 10, 25, 50, 100)
    private const val TEAM_GROWTH = 1.5

    /** How much faster a rank makes its helpers. */
    private const val RANK_POWER = 2.0
    private const val TOOL_POWER = 2.0
    private const val TOOL_GROWTH = 50.0

    /** What a level of each relic brings. */
    private const val RELIC_BONUS = 0.1
    private const val SKULL_CRITICAL = 1
    private const val HOURGLASS_HITS = 2

    /** One of so many chests is golden and has more in it. */
    private const val GOLDEN_CHEST = 10
    private const val GOLDEN_LEVELS = 5

    /** For every reached step of a goal. The coins are for the first one, the second one brings twice as much. */
    private const val GOAL_BONUS = 0.05
    private const val GOAL_COINS = 25L

    /** What a level of each talent brings. */
    private const val MOLE_LOOT = 0.1
    private const val ROBOT_COMBO = 1
    private const val BAT_DROP = 0.3
    private const val CART_CREW = 0.02
    private const val GOLEM_LOOT = 0.5
    private const val DRAGON_SECONDS = 1
    private const val UFO_SHARE = 0.01
    private const val STAR_BONUS = 0.05
    private const val BOT_BONUS = 0.1
    private const val TEAM_BONUS = 0.04
    private const val TRAINING_BONUS = 0.2
    private const val EXIT_STARS = 3
    private const val DEPTH_PER_STAR = 2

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

    fun isBoss(depth: Int) = depth % BOSS_EVERY == 0

    fun hardness(depth: Int): Double {
        val usual = FIRST_HARDNESS * GROWTH.pow(minOf(depth, EXIT_DEPTH) - 1) *
            DEEP_GROWTH.pow(maxOf(depth - EXIT_DEPTH, 0))
        return if (isBoss(depth)) usual * BOSS_HARDNESS else usual
    }

    /** What is inside, on top of the gold of the hits. */
    fun loot(state: MineState, depth: Int) = hardness(depth) * if (isBoss(depth)) {
        BOSS_GOLD * (1 + GOLEM_LOOT * state.talent(MineHelper.GOLEM))
    } else {
        LOOT_GOLD * (1 + MOLE_LOOT * state.talent(MineHelper.MOLE))
    } * relicFactor(state, MineRelic.GEM)

    /** For all bosses up to this depth. The first one brings a star, the next one two. */
    private fun bossStars(depth: Int) = (depth / BOSS_EVERY).let { it * (it + 1) / 2 }

    /** @param bots how many real bots of the user are on, they cheer up the helpers */
    fun perSecond(state: MineState, helper: MineHelper, bots: Int): Double {
        val count = state.count(helper)
        return count * helper.power * 2.0.pow(steps(MILESTONES, count)) * RANK_POWER.pow(state.rank(helper)) *
            starFactor(state) * mineFactor(state) * goalFactor(state) * botFactor(state, bots) *
            trainingFactor(state) * teamFactor(state) * relicFactor(state, MineRelic.AMULET)
    }

    /** How many of the [known] steps and of those behind them are reached. */
    private fun steps(known: List<Int>, count: Int) =
        known.count { count >= it } + (count - known.last()).coerceAtLeast(0) / NEXT_STEP

    private fun nextStep(known: List<Int>, count: Int) =
        known.find { it > count } ?: ((count / NEXT_STEP + 1) * NEXT_STEP)

    /** How many helpers there are at least of every kind. */
    private fun smallestKind(state: MineState) = MineHelper.entries.minOf(state::count)

    fun teamFactor(state: MineState) = TEAM_GROWTH.pow(steps(TEAMS, smallestKind(state)))

    /** How many of every kind the next bonus takes. */
    fun nextTeam(state: MineState) = nextStep(TEAMS, smallestKind(state))

    fun perSecond(state: MineState, bots: Int) = MineHelper.entries.sumOf { perSecond(state, it, bots) }

    fun hitPower(state: MineState, bots: Int): Double {
        val tool = state.tool.power * TOOL_POWER.pow(state.toolLevel) *
            starFactor(state) * mineFactor(state) * goalFactor(state)
        val share = TOOL_SHARE * (state.tool.ordinal + state.toolLevel) +
            STRENGTH_SHARE * state.level(MinePerk.STRENGTH) + UFO_SHARE * state.talent(MineHelper.UFO)
        return (tool + perSecond(state, bots) * share) * relicFactor(state, MineRelic.FOSSIL)
    }

    /** The next tool, or the same one a level higher behind the last one. */
    fun nextTool(state: MineState): NextTool = state.tool.next?.let { NextTool(it, 0, it.price) }
        ?: NextTool(state.tool, state.toolLevel + 1, state.tool.price * TOOL_GROWTH.pow(state.toolLevel + 1))

    /** For hits and helpers. */
    fun starFactor(state: MineState) = 1 + STAR_BONUS * state.stars

    /** As is this one: each mine makes everything stronger for good. */
    fun mineFactor(state: MineState) = MINE_GROWTH.pow(state.stats.mines - 1)

    /** For hits and helpers, too. */
    fun goalFactor(state: MineState) = 1 + GOAL_BONUS * state.goals.values.sum()

    fun relicFactor(state: MineState, relic: MineRelic) = 1 + RELIC_BONUS * state.level(relic)

    /** What the next step of a goal brings. */
    fun goalCoins(state: MineState, goal: MineGoal) = GOAL_COINS * (state.level(goal) + 1)

    fun isReached(state: MineState, goal: MineGoal) =
        goal.steps.getOrNull(state.level(goal))?.let { goal.reached(state) >= it } ?: false

    /** Each has levels of one relic in it. */
    fun openChests(state: MineState, count: Int, random: Random = Random): MineState {
        val found = List(count) {
            MineRelic.entries.random(random) to if (random.nextInt(GOLDEN_CHEST) == 0) GOLDEN_LEVELS else 1
        }
        val relics = found.fold(state.relics) { relics, (relic, levels) ->
            relics + (relic to (relics[relic] ?: 0) + levels)
        }
        return state.copy(relics = relics, chests = state.chests + count)
    }

    fun exitDepth(state: MineState) = EXIT_DEPTH + EXIT_STEP * (state.stats.mines - 1)

    /** Only for helpers, as is the next one. */
    fun botFactor(state: MineState, bots: Int) =
        1 + (BOT_BONUS + TEAM_BONUS * state.level(MinePerk.TEAM)) * bots.coerceAtMost(MAX_BOTS)

    fun trainingFactor(state: MineState) = 1 + TRAINING_BONUS * state.level(MinePerk.TRAINING)

    /** How many times a critical hit counts. */
    fun critical(state: MineState) = CRITICAL + FURY * state.level(MinePerk.FURY) +
        SKULL_CRITICAL * state.level(MineRelic.SKULL)

    /** Every how many hits one is critical. */
    fun combo(state: MineState) =
        COMBO - COMBO_STEP * state.level(MinePerk.COMBO) - ROBOT_COMBO * state.talent(MineHelper.ROBOT)

    fun nextMilestone(count: Int) = nextStep(MILESTONES, count)

    /** How much faster [count] more of them make everything. */
    fun gain(state: MineState, helper: MineHelper, count: Int, bots: Int) =
        perSecond(hire(state, helper, count), bots) - perSecond(state, bots)

    fun hire(state: MineState, helper: MineHelper, count: Int) =
        state.copy(helpers = state.helpers + (helper to state.count(helper) + count))

    fun price(state: MineState, helper: MineHelper, count: Int): Double =
        helper.price * PRICE_GROWTH.pow(state.count(helper)) * (PRICE_GROWTH.pow(count) - 1) / (PRICE_GROWTH - 1)

    fun perkPrice(state: MineState, perk: MinePerk): Int? = perk.prices.getOrNull(state.level(perk))

    fun isOpen(state: MineState, perk: MinePerk) = perk.needs == null || state.level(perk.needs) > 0

    fun freeStars(state: MineState) =
        state.stars - state.perks.entries.sumOf { (perk, level) -> perk.prices.take(level).sum() }

    /** How many stars moving on would bring now. */
    fun starsNow(state: MineState) = if (state.depth < exitDepth(state)) {
        0
    } else {
        EXIT_STARS + (state.depth - EXIT_DEPTH) / DEPTH_PER_STAR + state.level(MinePerk.STARGAZER)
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

    /** The part that comes from [stars], no matter whether they are spent. */
    fun coinsForStars(stars: Int) = (COINS_FOR_STARS * log2(1 + stars / FIRST_STARS)).toInt()

    fun coinsPerHour(state: MineState) = COINS_PER_HOUR + coinsForStars(state.stars) + state.level(MinePerk.RAISE)

    /** How many more stars it takes for the next coin an hour. */
    fun starsToNextCoin(stars: Int) =
        generateSequence(1) { it + 1 }.first { coinsForStars(stars + it) > coinsForStars(stars) }

    /** How many stars have come since the last one. */
    fun starsSinceCoin(stars: Int) = stars - (0..stars).first { coinsForStars(it) == coinsForStars(stars) }

    /** How many coins drops and bosses can bring in a day. */
    fun findLimit(state: MineState) = FOUND_A_DAY + BOUNTY * state.level(MinePerk.BOUNTY)

    /** How many of them are left [today]. */
    fun findsLeft(state: MineState, today: LocalDate) =
        findLimit(state) - if (state.foundOn == today) state.found else 0

    /** Pays for [count] drops and bosses. */
    fun find(state: MineState, count: Int, today: LocalDate): Pair<MineState, Long> {
        val coins = (count * FIND_COINS).coerceAtMost(findsLeft(state, today))
        if (coins <= 0) return state to 0
        val before = if (state.foundOn == today) state.found else 0
        return state.copy(found = before + coins, foundOn = today) to coins
    }

    fun coinsWait(state: MineState): Duration = COINS_WAIT[state.level(MinePerk.PIGGY)]

    /** How many coins the mine has brought until [now]. What is left of the hour counts for the next one. */
    fun collectCoins(state: MineState, now: Instant): Pair<MineState, Long> {
        val from = maxOf(state.coinsAt, now - coinsWait(state))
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
        val steamed = minOf(real, state.steam)
        val damage =
            (real + critical * (critical(state) - 1)) * hitPower(state, bots) + steamed * steamGold(state, bots)
        val worked = work(state, damage)
        return worked.copy(
            hits = state.hits + real,
            steam = state.steam - steamed,
            dugAt = from + HIT_TAKES.multipliedBy(real.toLong()),
            stats = worked.stats.copy(hits = state.stats.hits + real, criticals = state.stats.criticals + critical),
        )
    }

    /** How many hits full steam lasts. */
    fun steamHits(state: MineState) = STEAM_HITS + BOILER_HITS * state.level(MinePerk.BOILER) +
        HOURGLASS_HITS * state.level(MineRelic.HOURGLASS)

    /** What the helpers add to each of them. */
    fun steamGold(state: MineState, bots: Int) =
        (STEAM_SECONDS + DRAGON_SECONDS * state.talent(MineHelper.DRAGON)) * perSecond(state, bots)

    /** Work of the helpers for some hours, at once. */
    fun veinGold(state: MineState, bots: Int) = perSecond(state, bots) * VEIN.toSeconds()

    fun dropGold(state: MineState, bots: Int) =
        (1 + MAGNET_BONUS * state.level(MinePerk.MAGNET) + BAT_DROP * state.talent(MineHelper.BAT)) *
            (DROP_SECONDS * perSecond(state, bots) + DROP_HITS * hitPower(state, bots)) *
            relicFactor(state, MineRelic.FEATHER)

    /** All damage is gold, and there is some more inside. A boss also leaves full steam behind. */
    private fun work(state: MineState, damage: Double): MineState {
        var gold = state.gold + damage
        var progress = state.progress + damage
        var depth = state.depth
        while (progress >= hardness(depth)) {
            progress -= hardness(depth)
            gold += loot(state, depth)
            depth++
        }
        val bosses = (depth - 1) / BOSS_EVERY - (state.depth - 1) / BOSS_EVERY
        return reach(state, depth - 1).copy(
            gold = gold,
            progress = progress,
            depth = depth,
            steamAt = if (bosses > 0) state.settledAt else state.steamAt,
            stats = state.stats.copy(
                gold = state.stats.gold + gold - state.gold,
                opened = state.stats.opened + depth - state.depth,
                bosses = state.stats.bosses + bosses,
            ),
        )
    }

    /** Pays the stars for bosses that fall for the first time. */
    private fun reach(state: MineState, depth: Int): MineState {
        val record = maxOf(state.record, depth)
        return state.copy(record = record, stars = state.stars + bossStars(record) - bossStars(state.record))
    }

    /** How many helpers of a kind come along. */
    fun crew(state: MineState, helper: MineHelper) =
        (
            state.count(helper) *
                (CREW_SHARE * (1 + state.level(MinePerk.CREW)) + CART_CREW * state.talent(MineHelper.CART))
        ).toInt()

    /** A new mine. Gold and most helpers are left behind, everything else stays. */
    fun moveOn(state: MineState) = state.copy(
        gold = 0.0,
        depth = 1 + HEIRLOOM_DEPTH * state.level(MinePerk.HEIRLOOM),
        progress = 0.0,
        helpers = state.helpers.mapValues { (helper, _) -> crew(state, helper) },
        stars = state.stars + starsNow(state),
        stats = state.stats.copy(mines = state.stats.mines + 1),
    )
}
