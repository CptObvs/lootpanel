package io.github.cptobvs.lootpanel.mine

import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MineRulesTest {
    private val start = Instant.parse("2026-01-01T00:00:00Z")
    private val fresh = MineState(start, start - Duration.ofMinutes(1), start)

    @Test
    fun `opens chests and keeps what is left of the damage`() {
        // 15 for the first chest, 24 for the second one.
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
    fun `stars stay in a new mine`() {
        assertEquals(0, Mine.starsFor(24))
        assertEquals(3, Mine.starsFor(25))
        val old = fresh.copy(depth = 30, gold = 1e9, tool = MineTool.LASER, helpers = mapOf(MineHelper.MOLE to 3))
        val next = Mine.moveOn(old).copy(perks = mapOf(MinePerk.COMBO to 2))
        assertEquals(1 to 0.0, next.depth to next.gold)
        assertEquals(MineTool.FIST, next.tool)
        assertEquals(8, next.stars)
        assertEquals(5, Mine.freeStars(next))
        assertEquals(16, Mine.combo(next))
        assertEquals(1.4, Mine.hitPower(next, 0), 1e-9)
        assertNull(Mine.perkPrice(next.copy(perks = mapOf(MinePerk.COMBO to 5)), MinePerk.COMBO))
    }
}
