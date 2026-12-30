package io.github.cptobvs.lootpanel.mine

import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.instance.InstanceRepository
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
    private val json: JsonMapper,
    private val clock: Clock,
) : MineService {
    @Transactional
    override fun dig(userId: String, hits: Int) = change(userId) { state, bots ->
        Mine.dig(state, hits, clock.instant(), bots)
    }

    @Transactional
    override fun hire(userId: String, helper: MineHelper, count: Int) = change(userId) { state, _ ->
        pay(state, Mine.price(state, helper, count))
            .copy(helpers = state.helpers + (helper to state.count(helper) + count))
    }

    @Transactional
    override fun buyTool(userId: String) = change(userId) { state, _ ->
        val next = state.tool.next ?: throw ConflictException("There is nothing better")
        pay(state, next.price).copy(tool = next)
    }

    @Transactional
    override fun buyPerk(userId: String, perk: MinePerk) = change(userId) { state, _ ->
        val price = Mine.perkPrice(state, perk) ?: throw ConflictException("There is nothing better")
        if (price > Mine.freeStars(state)) throw ConflictException("You do not have enough stars")
        state.copy(perks = state.perks + (perk to state.level(perk) + 1))
    }

    @Transactional
    override fun catchDrop(userId: String) = change(userId) { state, bots ->
        if (state.dropAt > clock.instant()) throw ConflictException("The drop is gone")
        state.copy(gold = state.gold + Mine.dropGold(state, bots), dropAt = nextDrop(clock.instant()))
    }

    @Transactional
    override fun findVein(userId: String) = change(userId) { state, bots ->
        val gold = Mine.veinGold(state, bots)
        if (gold == 0.0) throw ConflictException("Hire a helper in the mine first")
        state.copy(gold = state.gold + gold)
    }

    @Transactional
    override fun moveOn(userId: String) = change(userId) { state, _ ->
        if (Mine.starsFor(state.depth) == 0) throw ConflictException("Dig deeper first")
        Mine.moveOn(state)
    }

    private fun pay(state: MineState, price: Double): MineState {
        if (price > state.gold) throw ConflictException("You do not have enough gold")
        return state.copy(gold = state.gold - price)
    }

    private fun change(userId: String, change: (MineState, Int) -> MineState): MineResponse {
        val bots = instances.findActive().count { it.userId == userId }.coerceAtMost(Mine.MAX_BOTS)
        val before = json.readValue<MineState>(
            mines.findLocked(userId) {
                val start = clock.instant()
                json.writeValueAsString(MineState(start, start, nextDrop(start)))
            },
        )
        // Only now, because another change may have been first.
        val now = clock.instant()
        val settled = Mine.settle(before, now, bots).let {
            if (now > it.dropAt + Mine.DROP_STAYS) it.copy(dropAt = nextDrop(now)) else it
        }
        val after = change(settled, bots)
        // A new mine starts at the top again.
        val opened = settled.depth - before.depth + (after.depth - settled.depth).coerceAtLeast(0)
        val today = payCoins(userId, opened)
        mines.save(userId, json.writeValueAsString(after), maxOf(settled.depth, after.depth))
        val away = AwayResponse(settled.gold - before.gold, settled.depth - before.depth)
            .takeIf { Duration.between(before.settledAt, now) >= AWAY && it.gold > 0 }
        return response(userId, after, bots, today, away, now)
    }

    /** A coin for each chest, up to a limit, because the first ones of a new mine open quickly. */
    private fun payCoins(userId: String, chests: Int): Long {
        val day = coins.today()
        val before = coins.changesSince(userId, day).filter { it.source == CoinSource.MINE }.sumOf { it.amount }
        val paid = chests.toLong().coerceAtMost(COINS_PER_DAY - before)
        coins.add(userId, CoinSource.MINE, paid)
        return before + paid
    }

    private fun nextDrop(now: Instant) = now.plusSeconds(Mine.DROP_PAUSE.random())

    private fun response(
        userId: String,
        state: MineState,
        bots: Int,
        coinsToday: Long,
        away: AwayResponse?,
        now: Instant,
    ): MineResponse {
        val combo = Mine.combo(state)
        return MineResponse(
            gold = state.gold,
            perSecond = Mine.perSecond(state, bots),
            hitPower = Mine.hitPower(state, bots),
            depth = state.depth,
            progress = state.progress,
            hardness = Mine.hardness(state.depth),
            combo = combo,
            comboHits = (state.hits % combo).toInt(),
            dropInSeconds = Duration.between(now, state.dropAt).toMillis() / 1000.0,
            tool = state.tool,
            nextTool = state.tool.next?.let { NextTool(it, it.price) },
            helpers = MineHelper.entries.map {
                HelperResponse(
                    helper = it,
                    count = state.count(it),
                    price = Mine.price(state, it, 1),
                    priceOfTen = Mine.price(state, it, 10),
                    perSecond = Mine.perSecond(state, it, bots),
                    nextMilestone = Mine.nextMilestone(state.count(it)),
                )
            },
            stars = Mine.freeStars(state),
            starsEarned = state.stars,
            starsNow = Mine.starsFor(state.depth),
            exitDepth = Mine.EXIT_DEPTH,
            perks = MinePerk.entries.map { PerkResponse(it, state.level(it), Mine.perkPrice(state, it)) },
            bots = bots,
            coins = coins.balance(userId),
            coinsToday = coinsToday,
            coinsPerDay = COINS_PER_DAY,
            away = away,
            best = mines.findBest(userId, SHOWN_SCORES),
        )
    }

    private companion object {
        const val COINS_PER_DAY = 20L
        const val SHOWN_SCORES = 5

        /** Shorter breaks are not worth a message. */
        val AWAY: Duration = Duration.ofMinutes(5)
    }
}
