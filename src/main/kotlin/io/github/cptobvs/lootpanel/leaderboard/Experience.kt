package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.results.DailyPoints
import java.time.LocalDate

/**
 * What the loot is worth. Only a part of each day counts, because otherwise whoever adds the most streamers wins.
 * Games need no limit: everyone finds the same ones.
 */
object Experience {
    private const val GAME = 50
    private const val DROP = 20
    private const val DROPS_PER_DAY = 2
    private const val POINTS_FOR_ONE = 100
    private const val POINTS_XP_PER_DAY = 20L
    private const val GAMES_XP_PER_DAY = 30

    fun of(
        games: Int,
        dropDays: List<LocalDate>,
        points: List<DailyPoints>,
        chests: List<OpenedChest>,
        played: List<GameReward>,
    ): Int {
        val drops = dropDays.groupingBy { it }.eachCount().values.sumOf { minOf(it, DROPS_PER_DAY) }
        // Who spends points does not lose anything.
        val watching = points.sumOf { minOf(it.gained / POINTS_FOR_ONE, POINTS_XP_PER_DAY) }
        val playing = played.groupBy(GameReward::day).values.sumOf { minOf(it.sumOf(GameReward::xp), GAMES_XP_PER_DAY) }
        return games * GAME + drops * DROP + watching.toInt() + chests.sumOf(OpenedChest::xp) + playing
    }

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
