package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.results.ClaimedDrop
import io.github.cptobvs.lootpanel.results.ClaimedDropRepository
import io.github.cptobvs.lootpanel.results.DropsReader
import io.github.cptobvs.lootpanel.results.FreeGame
import io.github.cptobvs.lootpanel.results.GameState
import io.github.cptobvs.lootpanel.results.GamesReader
import io.github.cptobvs.lootpanel.results.PointsChange
import io.github.cptobvs.lootpanel.results.PointsHistoryRepository
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

// shortcut: what deleted bots have collected does not count, keep totals per user once someone misses them
@Service
class LeaderboardServiceImpl(
    private val users: UserRepository,
    private val instances: InstanceRepository,
    private val gamesReader: GamesReader,
    private val dropsReader: DropsReader,
    private val claimedDrops: ClaimedDropRepository,
    private val pointsHistory: PointsHistoryRepository,
    private val chests: OpenedChestRepository,
    private val properties: AppProperties,
    private val clock: Clock,
) : LeaderboardService {
    private var known: List<LeaderboardEntry> = emptyList()
    private var knownUntil: Instant = Instant.MIN

    /** Reads the files of all bots, so not for every visitor again. */
    @Synchronized
    override fun entries(): List<LeaderboardEntry> {
        val now = clock.instant()
        if (now >= knownUntil) {
            val bots = instances.findAll().groupBy(Instance::userId)
            known = users.findAllByOrderByCreatedAt().filterNot(User::blocked)
                .map { user -> entry(user, bots[user.id].orEmpty(), now) }
                .filter { it.total != NOTHING }
            knownUntil = now + KEEP
        }
        return known
    }

    override fun chest(userId: String): ChestResponse {
        val opened = chests.findAll(userId)
        val today = dayOf(clock.instant())
        return ChestResponse(
            xp = opened.find { it.day == today }?.xp,
            streak = currentStreak(opened.map(OpenedChest::day).toSet(), today),
        )
    }

    override fun openChest(userId: String): ChestResponse {
        val xp = if (Random.nextInt(JACKPOT_CHANCE) == 0) JACKPOT_XP else Random.nextInt(MIN_XP, MAX_XP + 1)
        if (chests.add(userId, OpenedChest(dayOf(clock.instant()), xp))) forget()
        return chest(userId)
    }

    @Synchronized
    private fun forget() {
        knownUntil = Instant.MIN
    }

    private fun dayOf(time: Instant) = LocalDate.ofInstant(time, properties.bots.timezone)

    private fun entry(user: User, bots: List<Instance>, now: Instant): LeaderboardEntry {
        val start = now - PERIOD
        // Two bots with the same account find the same games.
        val games = bots.filter { it.type == BotType.GAMES }
            .flatMap { gamesReader.read(it.id).games }
            .filter { it.state == GameState.CLAIMED }
            .distinctBy { it.store to it.title }
        val drops = bots.flatMap(::drops)
        val points = bots.filter { it.type == BotType.TWITCH_POINTS }
            .flatMap { pointsHistory.changesSince(it.id, LocalDate.EPOCH) }
        val opened = chests.findAll(user.id)
        val firstDay = dayOf(now).minusDays(PERIOD.toDays() - 1)
        val total = loot(games, drops, points, opened)
        return LeaderboardEntry(
            userId = user.id,
            username = user.username,
            level = Experience.level(total.xp),
            total = total,
            lastThirtyDays = loot(
                games.filter { it.time?.isAfter(start) == true },
                drops.filter { it.claimedAt.isAfter(start) },
                points.filter { it.day >= firstDay },
                opened.filter { it.day >= firstDay },
            ),
            stores = games.distinctBy(FreeGame::store).size,
            longestStreak = longestStreak(opened.map(OpenedChest::day).toSet()),
        )
    }

    private fun loot(
        games: List<FreeGame>,
        drops: List<ClaimedDrop>,
        points: List<PointsChange>,
        chests: List<OpenedChest>,
    ) = Loot(
        games = games.size,
        drops = drops.size,
        points = points.sumOf(PointsChange::change),
        xp = Experience.of(games.size, drops.map { dayOf(it.claimedAt) }, points, chests),
    )

    private fun drops(bot: Instance): List<ClaimedDrop> = when (bot.type) {
        BotType.KICK_DROPS -> claimedDrops.findAll(bot.id)

        BotType.TWITCH_DROPS -> try {
            dropsReader.read(bot.id)
        } catch (_: BadGatewayException) {
            emptyList() // One bot must not hide the others.
        }

        else -> emptyList()
    }

    private companion object {
        val KEEP: Duration = Duration.ofMinutes(5)
        val PERIOD: Duration = Duration.ofDays(30)
        val NOTHING = Loot(0, 0, 0, 0)

        const val MIN_XP = 10
        const val MAX_XP = 50

        /** One in twenty chests is worth much more. */
        const val JACKPOT_CHANCE = 20
        const val JACKPOT_XP = 150
    }
}
