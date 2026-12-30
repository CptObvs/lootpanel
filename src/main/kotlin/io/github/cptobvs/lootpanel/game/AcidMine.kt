package io.github.cptobvs.lootpanel.game

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import java.time.Duration
import java.time.Instant

/**
 * @property stones the coins under each stone, 0 is acid
 * @property opened the turned stones, in this order
 * @property left whether the user went out before there was acid
 */
data class AcidVisit(
    val enteredAt: Instant,
    val stones: List<Int>,
    val opened: List<Int> = emptyList(),
    val left: Boolean = false,
)

/** The way back for those who have lost everything: a few coins for free, and a bit of courage brings more. */
object AcidMine {
    /** Nobody can get in with this many coins or more. */
    const val LIMIT = 10L

    /** So that nobody gives coins away all day just to come back. */
    val PAUSE: Duration = Duration.ofMinutes(30)
    const val LAST_STONE = 11L
    private val STONES = listOf(0, 0, 0, 2, 2, 3, 3, 4, 4, 5, 6, 8)

    /** There is always as much as this. */
    private const val LEAST = 5L
    private const val BURNED = 2

    fun enter(now: Instant) = AcidVisit(now, STONES.shuffled())

    fun turn(visit: AcidVisit, stone: Int) =
        if (stone in visit.opened) visit else visit.copy(opened = visit.opened + stone)

    fun isBurned(visit: AcidVisit) = visit.opened.any { visit.stones[it] == 0 }

    /** Also when there is only acid left. */
    fun isOver(visit: AcidVisit) =
        visit.left || isBurned(visit) ||
            visit.stones.withIndex().all { (stone, coins) -> coins == 0 || stone in visit.opened }

    /** What the user would take home now. */
    fun loot(visit: AcidVisit): Long {
        val found = visit.opened.sumOf { visit.stones[it].toLong() }
        return maxOf(LEAST, if (isBurned(visit)) found / BURNED else found)
    }
}

data class AcidStoneRequest(
    @field:Min(0) @field:Max(AcidMine.LAST_STONE) val stone: Int,
)

/**
 * @property stones the coins under each stone, 0 is acid and null not known yet. Empty before the first visit
 * @property loot what the user takes home, or would take home now
 * @property limit nobody can get in with this many coins or more
 * @property opensAt when the user can come back, unless they are inside
 */
data class AcidMineResponse(
    val stones: List<Int?>,
    val loot: Long,
    val over: Boolean,
    val burned: Boolean,
    val limit: Long,
    val opensAt: Instant?,
)
