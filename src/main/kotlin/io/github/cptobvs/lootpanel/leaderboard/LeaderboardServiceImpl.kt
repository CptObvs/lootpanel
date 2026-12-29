package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.results.ClaimedDrop
import io.github.cptobvs.lootpanel.results.ClaimedDropRepository
import io.github.cptobvs.lootpanel.results.DropsReader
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

// shortcut: what deleted bots have collected does not count, keep totals per user once someone misses them
@Service
class LeaderboardServiceImpl(
    private val users: UserRepository,
    private val instances: InstanceRepository,
    private val gamesReader: GamesReader,
    private val dropsReader: DropsReader,
    private val claimedDrops: ClaimedDropRepository,
    private val pointsHistory: PointsHistoryRepository,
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
        val firstDay = LocalDate.ofInstant(now, properties.bots.timezone).minusDays(PERIOD.toDays() - 1)
        return LeaderboardEntry(
            username = user.username,
            total = Loot(games.size, drops.size, points.sumOf(PointsChange::change)),
            lastThirtyDays = Loot(
                games = games.count { it.time?.isAfter(start) == true },
                drops = drops.count { it.claimedAt.isAfter(start) },
                points = points.filter { it.day >= firstDay }.sumOf(PointsChange::change),
            ),
        )
    }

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
        val NOTHING = Loot(0, 0, 0)
    }
}
