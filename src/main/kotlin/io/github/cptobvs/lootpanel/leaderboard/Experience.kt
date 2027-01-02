package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.results.DailyPoints
import java.time.LocalDate
import kotlin.math.sqrt

/**
 * What the loot is worth. Only a part of each day counts, because otherwise whoever adds the most streamers wins, and
 * the first day of a games bot, which finds everything of the last months, would decide the leaderboard.
 */
object Experience {
    private const val GAME = 40
    private const val GAMES_PER_DAY = 3
    private const val DROP = 25
    private const val DROPS_PER_DAY = 2

    /** Further drops of a day still count a little, so that nobody collects them for nothing. */
    private const val MORE_DROP = 5
    private const val MORE_DROPS_PER_DAY = 10
    private const val POINTS_FOR_ONE = 100
    private const val POINTS_XP_PER_DAY = 30L

    /** For being there, and once for games that are gone. */
    private const val PLAYED_XP_PER_DAY = 40
    private const val CASINO_FACTOR = 2

    /** @param gameDays null for games of which only the bot knows the day */
    fun of(
        gameDays: List<LocalDate?>,
        dropDays: List<LocalDate>,
        points: List<DailyPoints>,
        chests: List<OpenedChest>,
        played: List<GameReward>,
    ): XpParts {
        val games = countPerDay(gameDays.filterNotNull(), GAMES_PER_DAY) + gameDays.count { it == null }
        val drops = countPerDay(dropDays, DROPS_PER_DAY)
        val moreDrops = countPerDay(dropDays, DROPS_PER_DAY + MORE_DROPS_PER_DAY) - drops
        // Who spends points does not lose anything.
        val watching = points.sumOf { minOf(it.gained / POINTS_FOR_ONE, POINTS_XP_PER_DAY) }
        val playing = played.groupBy(GameReward::day).values.sumOf {
            minOf(it.sumOf(GameReward::xp), PLAYED_XP_PER_DAY)
        }
        return XpParts(
            games = games * GAME,
            drops = drops * DROP + moreDrops * MORE_DROP,
            points = watching.toInt(),
            visiting = chests.sumOf(OpenedChest::xp) + playing,
        )
    }

    /**
     * For all bets of a day together: 20 for 100 coins, 200 for 10,000. There is no limit, but more and more coins are
     * needed for each point. Many small bets bring as much as a big one.
     */
    fun ofCasino(stake: Long): Int = (CASINO_FACTOR * sqrt(stake.toDouble())).toInt()

    private fun countPerDay(days: List<LocalDate>, most: Int) =
        days.groupingBy { it }.eachCount().values.sumOf { minOf(it, most) }

    /** Every level takes 100 more than the one before. */
    fun level(xp: Int): Level {
        val number = generateSequence(1) { it + 1 }.first { startOf(it + 1) > xp }
        return Level(number, startOf(number), startOf(number + 1))
    }

    private fun startOf(level: Int) = 50 * level * (level - 1)
}

/** Number of days in a row, up to today. Today may still be missing. */
fun currentStreak(days: Set<LocalDate>, today: LocalDate): Int {
    val last = if (today in days) today else today.minusDays(1)
    return generateSequence(last) { it.minusDays(1) }.takeWhile { it in days }.count()
}

fun longestStreak(days: Set<LocalDate>): Int =
    days.filter { it.plusDays(1) !in days }.maxOfOrNull { currentStreak(days, it) } ?: 0
