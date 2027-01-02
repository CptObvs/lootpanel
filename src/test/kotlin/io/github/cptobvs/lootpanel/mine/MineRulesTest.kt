package io.github.cptobvs.lootpanel.mine

import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MineRulesTest {
    private val start = Instant.parse("2026-01-01T00:00:00Z")
    private val fresh = MineState(start, start - Duration.ofMinutes(1), start, start, start)

    @Test
    fun `breaks things and keeps what is left of the damage`() {
        // 15 for the first one, 24 for the second one.
        val state = Mine.dig(fresh, 20, start, 0)
        // Every 20th hit counts ten times.
        assertEquals(2, state.depth)
        assertEquals(14.0, state.progress)
        assertEquals(29 + 7.5, state.gold)
        assertEquals(20, state.hits)
    }

    @Test
    fun `counts no more hits than a hand can do`() {
        val tired = Mine.dig(fresh, 9_000, start, 0)
        assertEquals(1_000, tired.hits)
        // Asking more often does not help.
        assertEquals(1_000, Mine.dig(tired, 20, start, 0).hits)
        assertEquals(1_050, Mine.dig(tired, 9_000, start.plusSeconds(3), 0).hits)
        assertEquals(1_005, Mine.dig(tired, 5, start.plusSeconds(3), 0).hits)
        assertEquals(1_000, Mine.dig(tired, 5, start.minusSeconds(3), 0).hits)
    }

    @Test
    fun `helpers work on their own, but not for ever`() {
        val state = fresh.copy(helpers = mapOf(MineHelper.MOLE to 10))
        // Ten of them are twice as fast.
        assertEquals(6.0, Mine.perSecond(state, 0), 1e-9)
        assertEquals(9.0, Mine.perSecond(state, 9), 1e-9)
        val limit = Mine.settle(state, start + Duration.ofHours(4), 0).gold
        assertEquals(limit, Mine.settle(state, start + Duration.ofDays(9), 0).gold)
        val rested = state.copy(perks = mapOf(MinePerk.NIGHT to 5))
        assertTrue(Mine.settle(rested, start + Duration.ofDays(9), 0).gold > 4 * limit)
        // Nobody gets the same time twice.
        assertEquals(state, Mine.settle(state, start.minusSeconds(9), 0))
    }

    @Test
    fun `ten at once cost as much as one after the other`() {
        val single = (0..9).sumOf { Mine.price(fresh.copy(helpers = mapOf(MineHelper.BAT to it)), MineHelper.BAT, 1) }
        assertEquals(single, Mine.price(fresh, MineHelper.BAT, 10), 1e-6)
    }

    @Test
    fun `a new mine is stronger and keeps more than it takes`() {
        assertEquals(0, Mine.starsNow(fresh.copy(depth = 20)))
        assertEquals(3, Mine.starsNow(fresh.copy(depth = 21)))
        val old = fresh.copy(depth = 26, gold = 1e9, tool = MineTool.LASER, helpers = mapOf(MineHelper.MOLE to 39))
        val next = Mine.moveOn(old).copy(perks = mapOf(MinePerk.COMBO to 1))
        assertEquals(1 to 0.0, next.depth to next.gold)
        assertEquals(MineTool.LASER, next.tool)
        assertEquals(3, next.count(MineHelper.MOLE))
        // The exit is deeper now.
        assertEquals(0 to 3, Mine.starsNow(next.copy(depth = 23)) to Mine.exitDepth(next) - Mine.exitDepth(old))
        assertEquals(5, next.stars)
        assertEquals(2, next.stats.mines)
        assertEquals(4, Mine.freeStars(next))
        assertEquals(18, Mine.combo(next))
        assertEquals(1.25 * 1.5, Mine.hitPower(next.copy(tool = MineTool.FIST, helpers = emptyMap()), 0), 1e-9)
        assertNull(Mine.perkPrice(next.copy(perks = mapOf(MinePerk.COMBO to 5)), MinePerk.COMBO))
    }

    @Test
    fun `a boss brings stars the first time`() {
        assertEquals(3 * 1.6, Mine.hardness(10) / Mine.hardness(9), 1e-9)
        val busy = fresh.copy(depth = 10, helpers = mapOf(MineHelper.CART to 1))
        val opened = Mine.settle(busy, start.plusSeconds(40), 0)
        assertEquals(10, opened.record)
        assertEquals(1, opened.stars)
        assertEquals(opened.stats.gold, opened.gold)
        val again = Mine.settle(busy.copy(record = 12), start.plusSeconds(40), 0)
        assertEquals(0 to 12, again.stars to again.record)
        // Two at once bring the stars of both.
        assertEquals(3, Mine.settle(busy.copy(depth = 22), start + Duration.ofDays(1), 0).stars)
        assertEquals(1, opened.stats.bosses)
    }

    @Test
    fun `skills change the numbers`() {
        fun with(perk: MinePerk, level: Int) = fresh.copy(perks = mapOf(perk to level))
        assertFalse(Mine.isOpen(fresh, MinePerk.COMBO))
        assertTrue(Mine.isOpen(with(MinePerk.STEADY, 1), MinePerk.COMBO))
        assertEquals(20, Mine.critical(with(MinePerk.FURY, 2)))
        assertEquals(6, Mine.moveOn(with(MinePerk.HEIRLOOM, 1)).depth)
        assertEquals(2.0, Mine.trainingFactor(with(MinePerk.TRAINING, 5)), 1e-9)
        assertEquals(1.6, Mine.botFactor(with(MinePerk.TEAM, 5), 2), 1e-9)
        val crew = with(MinePerk.CREW, 2).copy(helpers = mapOf(MineHelper.MOLE to 50))
        assertEquals(15, Mine.moveOn(crew).count(MineHelper.MOLE))
        assertTrue(Mine.dropPause(with(MinePerk.LOOKOUT, 3)) <= 132)
        assertEquals(6, Mine.starsNow(with(MinePerk.STARGAZER, 3).copy(depth = 21)))
    }

    @Test
    fun `brings coins for as long as a day, more with every star`() {
        assertEquals(0L, Mine.collectCoins(fresh, start).second)
        val (paid, coins) = Mine.collectCoins(fresh, start + Duration.ofMinutes(50))
        assertEquals(3L, coins)
        // The other five minutes are not lost.
        assertEquals(1L, Mine.collectCoins(paid, start + Duration.ofHours(1)).second)
        assertEquals(4 * 24L, Mine.collectCoins(fresh, start + Duration.ofDays(9)).second)
        val patient = fresh.copy(perks = mapOf(MinePerk.PIGGY to 3))
        assertEquals(4 * 72L, Mine.collectCoins(patient, start + Duration.ofDays(9)).second)

        assertEquals(listOf(0, 3, 14, 26), listOf(0, 4, 100, 2_000).map(Mine::coinsForStars))
        assertEquals(12, Mine.coinsPerHour(fresh.copy(stars = 12, perks = mapOf(MinePerk.RAISE to 2))))
        val since = Mine.starsSinceCoin(12)
        assertEquals(Mine.coinsForStars(12), Mine.coinsForStars(12 - since))
        assertTrue(Mine.coinsForStars(12 - since - 1) < Mine.coinsForStars(12))
        val missing = Mine.starsToNextCoin(12)
        assertEquals(Mine.coinsForStars(12), Mine.coinsForStars(11 + missing))
        assertEquals(Mine.coinsForStars(12) + 1, Mine.coinsForStars(12 + missing))
    }

    @Test
    fun `drops and bosses bring coins up to a limit a day, also in a new mine`() {
        val today = LocalDate.parse("2026-01-01")
        val (some, coins) = Mine.find(fresh, 3, today)
        assertEquals(30L, coins)
        val (all, rest) = Mine.find(Mine.moveOn(some), 99, today)
        assertEquals(70L, rest)
        assertEquals(0L, Mine.find(all, 1, today).second)
        assertEquals(10L, Mine.find(all, 1, today.plusDays(1)).second)
        assertEquals(50L, Mine.findsLeft(all.copy(perks = mapOf(MinePerk.BOUNTY to 1)), today))
    }

    @Test
    fun `every kind of helper has a talent that stays`() {
        fun with(helper: MineHelper, level: Int) = fresh.copy(talents = mapOf(helper to level))
        assertEquals(1.5, Mine.loot(with(MineHelper.MOLE, 5), 1) / Mine.loot(fresh, 1), 1e-9)
        assertEquals(1.0, Mine.loot(with(MineHelper.MOLE, 5), 10) / Mine.loot(fresh, 10), 1e-9)
        assertEquals(3.5, Mine.loot(with(MineHelper.GOLEM, 5), 10) / Mine.loot(fresh, 10), 1e-9)
        assertEquals(5, Mine.combo(with(MineHelper.ROBOT, 5).copy(perks = mapOf(MinePerk.COMBO to 5))))
        assertEquals(2.5, Mine.dropGold(with(MineHelper.BAT, 5), 0) / Mine.dropGold(fresh, 0), 1e-9)
        val busy = with(MineHelper.DRAGON, 5).copy(helpers = mapOf(MineHelper.MOLE to 1))
        assertEquals(9 * 0.3, Mine.steamGold(busy, 0), 1e-9)
        assertEquals(1 + 0.05 * 0.3, Mine.hitPower(busy.copy(talents = mapOf(MineHelper.UFO to 5)), 0), 1e-9)
        val moved = Mine.moveOn(with(MineHelper.CART, 5).copy(helpers = mapOf(MineHelper.MOLE to 50)))
        assertEquals(10 to 5, moved.count(MineHelper.MOLE) to moved.talent(MineHelper.CART))
        assertEquals(300.0, MineHelper.MOLE.talentPrice(0))
        assertEquals(100.0, MineHelper.MOLE.talentPrice(6) / MineHelper.MOLE.talentPrice(5), 1e-9)
    }

    @Test
    fun `some of every kind make all of them faster`() {
        val all = MineHelper.entries.associateWith { 10 }
        val team = fresh.copy(helpers = all)
        assertEquals(1.5 * 1.5 to 25, Mine.teamFactor(team) to Mine.nextTeam(team))
        val gap = team.copy(helpers = all - MineHelper.DRAGON)
        assertEquals(1.0 to 1, Mine.teamFactor(gap) to Mine.nextTeam(gap))

        fun of(count: Int) = team.copy(helpers = all.mapValues { count })
        assertEquals(150, Mine.nextTeam(of(100)))
        assertEquals(1.5, Mine.teamFactor(of(150)) / Mine.teamFactor(of(149)), 1e-9)
    }

    @Test
    fun `ranks, tools and milestones never end`() {
        fun moles(count: Int, learned: Int) =
            fresh.copy(helpers = mapOf(MineHelper.MOLE to count), talents = mapOf(MineHelper.MOLE to learned))
        assertEquals(8.0, Mine.perSecond(moles(1, 8), 0) / Mine.perSecond(moles(1, 5), 0), 1e-9)
        assertEquals(5 to 3, moles(1, 8).let { it.talent(MineHelper.MOLE) to it.rank(MineHelper.MOLE) })
        assertEquals(listOf(200, 250, 300), listOf(199, 200, 250).map(Mine::nextMilestone))
        assertEquals(2.0 * 250 / 249, Mine.perSecond(moles(250, 0), 0) / Mine.perSecond(moles(249, 0), 0), 1e-9)
        val last = fresh.copy(tool = MineTool.LASER, toolLevel = 2)
        assertEquals(40_000.0, Mine.hitPower(last, 0))
        assertEquals(MineTool.LASER to 3, Mine.nextTool(last).let { it.tool to it.level })
    }

    @Test
    fun `chests and goals make everything stronger`() {
        val state = Mine.openChests(fresh.copy(stats = MineStats(bosses = 60)), 50, Random(1))
        assertEquals(10, state.closedChests())
        assertTrue(state.relics.values.sum() in 50..250)
        val found = fresh.copy(relics = mapOf(MineRelic.FOSSIL to 5, MineRelic.SKULL to 2, MineRelic.HOURGLASS to 3))
        assertEquals(1.5, Mine.hitPower(found, 0), 1e-9)
        assertEquals(12 to 56, Mine.critical(found) to Mine.steamHits(found))

        val deep = fresh.copy(record = 60)
        assertTrue(Mine.isReached(deep, MineGoal.DEPTH))
        assertTrue(Mine.isReached(deep.copy(goals = mapOf(MineGoal.DEPTH to 1)), MineGoal.DEPTH))
        val paid = deep.copy(goals = mapOf(MineGoal.DEPTH to 2))
        assertFalse(Mine.isReached(paid, MineGoal.DEPTH))
        assertFalse(Mine.isReached(deep.copy(goals = mapOf(MineGoal.DEPTH to 6)), MineGoal.DEPTH))
        assertEquals(1.1, Mine.hitPower(paid, 0), 1e-9)
        assertEquals(75, Mine.goalCoins(paid, MineGoal.DEPTH))
    }

    @Test
    fun `helpers join in while there is steam`() {
        val steamed = fresh.copy(depth = 15, helpers = mapOf(MineHelper.ROBOT to 1), steam = 5)
        val state = Mine.dig(steamed, 8, start, 0)
        assertEquals(0, state.steam)
        assertEquals(8 * Mine.hitPower(steamed, 0) + 5 * 4 * 2.2, state.gold, 1e-9)
        // A boss leaves new steam behind.
        val waiting = steamed.copy(depth = 10, steamAt = start.plusSeconds(500))
        assertEquals(waiting.steamAt, Mine.dig(waiting, 8, start, 0).steamAt)
        assertEquals(start, Mine.dig(waiting.copy(progress = Mine.hardness(10) - 1), 8, start, 0).steamAt)
    }
}
