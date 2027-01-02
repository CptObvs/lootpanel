package io.github.cptobvs.lootpanel.mine

import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.shop.ShopRepository
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.time.Clock
import java.time.Duration
import java.time.Instant

@Service
class MineServiceImpl(
    private val mines: MineRepository,
    private val instances: InstanceRepository,
    private val coins: Coins,
    private val shop: ShopRepository,
    private val shaft: SharedShaft,
    private val users: UserRepository,
    private val events: ApplicationEventPublisher,
    private val json: JsonMapper,
    private val clock: Clock,
) : MineService {
    @Transactional
    override fun dig(userId: String, hits: Int): MineResponse {
        if (hits > 0) shaft.join(userId)
        return change(userId) { state, bots -> Mine.dig(state, hits, clock.instant(), bots) }
    }

    @Transactional
    override fun hire(userId: String, helper: MineHelper, count: Int) = change(userId) { state, _ ->
        Mine.hire(pay(state, Mine.price(state, helper, count)), helper, count)
    }

    @Transactional
    override fun buyTool(userId: String) = change(userId) { state, _ ->
        val next = Mine.nextTool(state)
        pay(state, next.price).copy(tool = next.tool, toolLevel = next.level)
    }

    @Transactional
    override fun buyTalent(userId: String, helper: MineHelper) = change(userId) { state, _ ->
        if (state.count(helper) == 0) throw ConflictException("Hire a helper in the mine first")
        val level = state.learned(helper)
        pay(state, helper.talentPrice(level)).copy(talents = state.talents + (helper to level + 1))
    }

    @Transactional
    override fun buyPerk(userId: String, perk: MinePerk) = change(userId) { state, _ ->
        if (!Mine.isOpen(state, perk)) throw ConflictException("Another skill comes first")
        val price = Mine.perkPrice(state, perk) ?: throw ConflictException("There is nothing better")
        if (price > Mine.freeStars(state)) throw ConflictException("You do not have enough stars")
        state.copy(perks = state.perks + (perk to state.level(perk) + 1))
    }

    @Transactional
    override fun openChests(userId: String, all: Boolean) = change(userId) { state, _ ->
        if (state.closedChests() <= 0) throw ConflictException("There is no chest left")
        Mine.openChests(state, if (all) state.closedChests() else 1)
    }

    @Transactional
    override fun claimGoal(userId: String, goal: MineGoal) = change(userId) { state, _ ->
        if (!Mine.isReached(state, goal)) throw ConflictException("This goal is not reached yet")
        coins.add(userId, CoinSource.MINE_REWARD, Mine.goalCoins(state, goal))
        state.copy(goals = state.goals + (goal to state.level(goal) + 1))
    }

    @Transactional
    override fun catchDrop(userId: String) = change(userId) { state, bots ->
        if (state.dropAt > clock.instant()) throw ConflictException("The drop is gone")
        state.copy(gold = state.gold + Mine.dropGold(state, bots), dropAt = nextDrop(state, clock.instant()))
            .let {
                it.copy(stats = it.stats.copy(gold = it.stats.gold + it.gold - state.gold, drops = it.stats.drops + 1))
            }
    }

    @Transactional
    override fun startSteam(userId: String) = change(userId) { state, _ ->
        val now = clock.instant()
        if (state.helpers.isEmpty()) throw ConflictException("Hire a helper in the mine first")
        if (state.steamAt > now) throw ConflictException("There is no full steam yet")
        state.copy(steam = Mine.steamHits(state), steamAt = now + Mine.STEAM_PAUSE)
    }

    @Transactional
    override fun buyVein(userId: String, price: Long) = change(userId) { state, bots ->
        val gold = Mine.veinGold(state, bots)
        if (gold == 0.0) throw ConflictException("Hire a helper in the mine first")
        coins.spend(userId, CoinSource.SHOP, price)
        state.copy(gold = state.gold + gold)
    }

    @Transactional
    override fun digShared(userId: String, coins: Long) = change(userId, coins) { state, _ -> state }

    @Transactional
    override fun moveOn(userId: String) = change(userId) { state, _ ->
        if (Mine.starsNow(state) == 0) throw ConflictException("Dig deeper first")
        Mine.moveOn(state)
    }

    override fun partnerCoins(userId: String) =
        mines.find(userId)?.let { json.readValue<MineState>(it).level(MinePerk.PARTNER).toLong() } ?: 0

    private fun pay(state: MineState, price: Double): MineState {
        if (price > state.gold) throw ConflictException("You do not have enough gold")
        return state.copy(gold = state.gold - price)
    }

    /** @param forAll coins to put into the shaft of all users */
    private fun change(userId: String, forAll: Long = 0, change: (MineState, Int) -> MineState): MineResponse {
        val bots = instances.findActive().count { it.userId == userId }.coerceAtMost(Mine.MAX_BOTS)
        val before = json.readValue<MineState>(
            mines.findLocked(userId) {
                val start = clock.instant()
                json.writeValueAsString(
                    MineState(start, start, start, start, start).let {
                        it.copy(dropAt = nextDrop(it, start))
                    },
                )
            },
        )
        // Only now, because another change may have been first.
        val now = clock.instant()
        val finished = shaft.collect(userId)
        coins.add(userId, CoinSource.SHARED, finished * SharedShaft.COINS)
        val rewarded = before.copy(stars = before.stars + finished * SharedShaft.STARS)
        val (paid, newCoins) = Mine.collectCoins(rewarded, now)
        coins.add(userId, CoinSource.MINE, newCoins)
        val settled = Mine.settle(paid, now, bots).let {
            if (now > it.dropAt + Mine.DROP_STAYS) missDrop(it, now, bots) else it
        }
        val changed = change(settled, bots)
        val finds = changed.stats.bosses - before.stats.bosses + changed.stats.drops - settled.stats.drops
        val (after, foundCoins) = Mine.find(changed, finds, coins.today())
        coins.add(userId, CoinSource.MINE_FIND, foundCoins)
        // A new mine starts at the top again.
        val opened = settled.depth - before.depth + (after.depth - settled.depth).coerceAtLeast(0)
        MineReward.entries.filter { it.depth in before.record + 1..after.record }.forEach { give(userId, it) }
        mines.save(userId, json.writeValueAsString(after), maxOf(settled.depth, after.depth))
        if (forAll > 0) coins.spend(userId, CoinSource.SHARED_HELP, forAll)
        val others = shaft.countOthers(userId)
        digTogether(userId, opened * (if (others > 0) SharedShaft.TOGETHER else 1) + forAll)
        val away = AwayResponse(settled.gold - before.gold, newCoins)
            .takeIf { Duration.between(before.settledAt, now) >= AWAY && (it.gold > 0 || it.coins > 0) }
        return response(userId, after, bots, away, now, shared(userId, finished, others))
    }

    private fun digTogether(userId: String, metres: Long) {
        if (metres <= 0) return
        shaft.dig(userId, metres)
        val (layer, done) = shaft.state()
        val name = users.findByIdOrNull(userId)?.takeIf { it.onLeaderboard }?.username
        events.publishEvent(ShaftDug(userId, name, metres, layer, done, SharedShaft.goal(layer)))
    }

    private fun give(userId: String, reward: MineReward) {
        coins.add(userId, CoinSource.MINE_REWARD, reward.coins)
        repeat(reward.shields) { shop.addShield(userId, most = Int.MAX_VALUE) }
        reward.flair?.let { shop.addFlair(userId, it) }
        reward.nameColor?.let { shop.addNameColor(userId, it) }
    }

    /** Somebody else may catch it, but without coins. After a long break it is still only one. */
    private fun missDrop(state: MineState, now: Instant, bots: Int): MineState {
        val gold = if (state.level(MinePerk.CATCHER) > 0) Mine.dropGold(state, bots) else 0.0
        return state.copy(
            gold = state.gold + gold,
            dropAt = nextDrop(state, now),
            stats = state.stats.copy(gold = state.stats.gold + gold),
        )
    }

    private fun nextDrop(state: MineState, now: Instant) = now.plusSeconds(Mine.dropPause(state))

    private fun shared(userId: String, finished: Int, others: Int): SharedShaftResponse {
        val (layer, metres) = shaft.state()
        return SharedShaftResponse(
            layer = layer,
            metres = metres,
            goal = SharedShaft.goal(layer),
            own = shaft.metresOf(userId, layer),
            helpers = shaft.findHelpers(userId, layer, SHOWN_SCORES),
            coins = SharedShaft.COINS,
            stars = SharedShaft.STARS,
            others = others,
            together = SharedShaft.TOGETHER,
            finished = finished,
        )
    }

    private fun response(
        userId: String,
        state: MineState,
        bots: Int,
        away: AwayResponse?,
        now: Instant,
        shared: SharedShaftResponse,
    ): MineResponse {
        val combo = Mine.combo(state)
        return MineResponse(
            gold = state.gold,
            perSecond = Mine.perSecond(state, bots),
            hitPower = Mine.hitPower(state, bots),
            depth = state.depth,
            progress = state.progress,
            targets = List(TARGETS_AHEAD) {
                val depth = state.depth + it
                MineTargetResponse(Mine.hardness(depth), Mine.loot(state, depth), Mine.isBoss(depth))
            },
            critical = Mine.critical(state),
            combo = combo,
            comboHits = (state.hits % combo).toInt(),
            dropInSeconds = Duration.between(now, state.dropAt).toMillis() / 1000.0,
            tool = state.tool,
            toolLevel = state.toolLevel,
            nextTool = Mine.nextTool(state),
            helpers = MineHelper.entries.map {
                HelperResponse(
                    helper = it,
                    count = state.count(it),
                    price = Mine.price(state, it, 1),
                    priceOfTen = Mine.price(state, it, 10),
                    perSecond = Mine.perSecond(state, it, bots),
                    gain = Mine.gain(state, it, 1, bots),
                    gainOfTen = Mine.gain(state, it, 10, bots),
                    nextMilestone = Mine.nextMilestone(state.count(it)),
                    talent = state.talent(it),
                    rank = state.rank(it),
                    talentPrice = it.talentPrice(state.learned(it)),
                )
            },
            relics = MineRelic.entries.map { RelicResponse(it, state.level(it)) },
            chests = state.closedChests(),
            goals = MineGoal.entries.map {
                GoalResponse(
                    goal = it,
                    step = state.level(it),
                    steps = it.steps.size,
                    reached = it.reached(state),
                    needed = it.steps.getOrNull(state.level(it)),
                    coins = Mine.goalCoins(state, it),
                )
            },
            stars = Mine.freeStars(state),
            starsEarned = state.stars,
            starsNow = Mine.starsNow(state),
            exitDepth = Mine.exitDepth(state),
            crew = MineHelper.entries.sumOf { Mine.crew(state, it) },
            starsSinceCoin = Mine.starsSinceCoin(state.stars),
            starsToNextCoin = Mine.starsToNextCoin(state.stars),
            coinsAfterMove = Mine.coinsPerHour(Mine.moveOn(state)),
            steam = MineSteam(
                hits = state.steam,
                most = Mine.steamHits(state),
                gold = Mine.steamGold(state, bots),
                inSeconds = Duration.between(now, state.steamAt).toMillis() / 1000.0,
            ),
            perks = MinePerk.entries.map {
                PerkResponse(
                    perk = it,
                    branch = it.branch,
                    level = state.level(it),
                    levels = it.prices.size,
                    price = Mine.perkPrice(state, it),
                    open = Mine.isOpen(state, it),
                )
            },
            record = state.record,
            rewards = MineReward.entries.map { MineRewardResponse(it, it.depth, it.coins) },
            stats = state.stats,
            factors = MineFactors(
                stars = Mine.starFactor(state),
                mines = Mine.mineFactor(state),
                nextMine = Mine.mineFactor(Mine.moveOn(state)),
                bots = Mine.botFactor(state, bots),
                training = Mine.trainingFactor(state),
                team = Mine.teamFactor(state),
                goals = Mine.goalFactor(state),
                relics = Mine.relicFactor(state, MineRelic.AMULET),
            ),
            nextTeam = Mine.nextTeam(state),
            bots = bots,
            coins = coins.balance(userId),
            coinsPerHour = Mine.coinsPerHour(state),
            coinParts = MineCoinParts(
                base = Mine.COINS_PER_HOUR,
                stars = Mine.coinsForStars(state.stars),
                raise = state.level(MinePerk.RAISE),
            ),
            coinsWaitHours = Mine.coinsWait(state).toHours().toInt(),
            finds = MineFinds(Mine.FIND_COINS, Mine.findsLeft(state, coins.today()), Mine.findLimit(state)),
            away = away,
            best = mines.findBest(userId, SHOWN_SCORES),
            shared = shared,
        )
    }

    private companion object {
        const val SHOWN_SCORES = 5
        const val TARGETS_AHEAD = 30

        /** Shorter breaks are not worth a message. */
        val AWAY: Duration = Duration.ofMinutes(5)
    }
}
