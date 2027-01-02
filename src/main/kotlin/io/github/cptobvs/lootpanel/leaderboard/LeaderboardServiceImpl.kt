package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.epic.withoutPlatform
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.mine.MineRepository
import io.github.cptobvs.lootpanel.results.ClaimedDrop
import io.github.cptobvs.lootpanel.results.ClaimedDropRepository
import io.github.cptobvs.lootpanel.results.DailyPoints
import io.github.cptobvs.lootpanel.results.DropsReader
import io.github.cptobvs.lootpanel.results.FreeGame
import io.github.cptobvs.lootpanel.results.GameState
import io.github.cptobvs.lootpanel.results.PointsHistoryRepository
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.event.TransactionalEventListener
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

// shortcut: what deleted bots have collected does not count, keep totals per user once someone misses them
@Service
class LeaderboardServiceImpl(
    private val users: UserRepository,
    private val instances: InstanceRepository,
    private val botGames: BotGames,
    private val dropsReader: DropsReader,
    private val claimedDrops: ClaimedDropRepository,
    private val pointsHistory: PointsHistoryRepository,
    private val chests: OpenedChestRepository,
    private val gameRewards: GameRewardRepository,
    private val mines: MineRepository,
    private val coins: Coins,
    private val casinoStakes: CasinoStakeRepository,
    private val properties: AppProperties,
    private val clock: Clock,
) : LeaderboardService {
    private var known: List<LeaderboardEntry> = emptyList()
    private var knownUntil: Instant = Instant.MIN

    override fun entries(userId: String): List<LeaderboardEntry> {
        val hidden = users.findHiddenIds() - userId
        // Balances and bets change all the time, the rest is a few minutes old.
        val balances = coins.balances()
        val stakes = casinoStakes.findAll().groupBy(CasinoStake::userId)
        return all().filter { it.userId !in hidden }
            .map { withCasino(it, stakes[it.userId].orEmpty()).copy(coins = balances[it.userId] ?: 0) }
            .filter { it.total != NOTHING }
    }

    override fun experience(userId: String): UserExperience {
        val today = dayOf(clock.instant())
        val stakes = casinoStakes.findAll().filter { it.userId == userId }
        val entry = all().find { it.userId == userId }?.let { withCasino(it, stakes) }
        return UserExperience(
            xp = entry?.total?.xp ?: 0,
            level = entry?.level ?: Experience.level(0),
            stakedToday = stakes.find { it.day == today }?.stake ?: 0,
        )
    }

    private fun withCasino(entry: LeaderboardEntry, stakes: List<CasinoStake>): LeaderboardEntry {
        val firstDay = firstDay(clock.instant())
        val total = entry.total.withCasino(stakes.sumOf { Experience.ofCasino(it.stake) })
        val recent = stakes.filter { it.day >= firstDay }.sumOf { Experience.ofCasino(it.stake) }
        return entry.copy(
            total = total,
            lastThirtyDays = entry.lastThirtyDays.withCasino(recent),
            level = Experience.level(total.xp),
        )
    }

    private fun firstDay(now: Instant) = dayOf(now).minusDays(PERIOD.toDays() - 1)

    @Transactional
    override fun show(userId: String, visible: Boolean) {
        users.findLockedById(userId)!!.onLeaderboard = visible
    }

    /** Everybody, without the casino. Reads the files of all bots, so not for every visitor again. */
    @Synchronized
    private fun all(): List<LeaderboardEntry> {
        val now = clock.instant()
        if (now >= knownUntil) {
            val bots = instances.findAll().groupBy(Instance::userId)
            val points = pointsHistory.dailyByUser()
            known = users.findAllByOrderByCreatedAt().filterNot(User::blocked)
                .map { user -> entry(user, bots[user.id].orEmpty(), points[user.id].orEmpty(), now) }
            knownUntil = now + KEEP
        }
        return known
    }

    @Transactional
    override fun visit(userId: String) {
        val now = clock.instant()
        val today = dayOf(now)
        val visits = gameRewards.findAll(userId).count { it.day == today && it.source.startsWith(GameReward.VISIT) }
        if (visits >= VISITS_PER_DAY) return
        // Several tabs and reloads share the same few minutes. No coins, and the leaderboard may lag behind.
        val slot = now.epochSecond / VISIT_EVERY.toSeconds()
        gameRewards.add(userId, today, GameReward.VISIT + slot, VISIT_XP)
    }

    @TransactionalEventListener
    fun onChanged(event: LootChanged) = forget()

    @Synchronized
    private fun forget() {
        knownUntil = Instant.MIN
    }

    private fun dayOf(time: Instant) = LocalDate.ofInstant(time, properties.bots.timezone)

    private fun entry(user: User, bots: List<Instance>, points: List<DailyPoints>, now: Instant): LeaderboardEntry {
        val start = now - PERIOD
        // Two bots with the same account find the same games and drops.
        val games = botGames.of(bots).filter { it.state == GameState.CLAIMED }
            .distinctBy { it.store to it.title }
        val drops = bots.flatMap(::drops).distinctBy { it.dropId ?: it }
        val opened = chests.findAll(user.id)
        val played = gameRewards.findAll(user.id)
        val firstDay = firstDay(now)
        val total = loot(games, drops, points, opened, played)
        return LeaderboardEntry(
            userId = user.id,
            username = user.username,
            flair = user.flair,
            nameColor = user.nameColor,
            badge = user.badgeAt(now),
            level = Experience.level(total.xp),
            total = total,
            lastThirtyDays = loot(
                games.filter { it.time?.isAfter(start) == true },
                drops.filter { it.claimedAt.isAfter(start) },
                points.filter { it.day >= firstDay },
                opened.filter { it.day >= firstDay },
                played.filter { it.day >= firstDay },
            ),
            stores = games.distinctBy(FreeGame::store).size,
            longestStreak = longestStreak(opened.map(OpenedChest::day).toSet()),
            visits = played.filter { it.source.startsWith(GameReward.VISIT) }.distinctBy(GameReward::day).size,
            depth = mines.bestDepth(user.id),
        )
    }

    private fun loot(
        games: List<FreeGame>,
        drops: List<ClaimedDrop>,
        points: List<DailyPoints>,
        chests: List<OpenedChest>,
        played: List<GameReward>,
    ): Loot {
        val parts = Experience.of(
            // The same game for Android and iOS is only worth something once.
            games.distinctBy { it.store to withoutPlatform(it.title) }.map { game -> game.time?.let(::dayOf) },
            drops.map { dayOf(it.claimedAt) },
            points,
            chests,
            played,
        )
        return Loot(games.size, drops.size, points.sumOf(DailyPoints::change), parts.sum(), parts)
    }

    private fun drops(bot: Instance): List<ClaimedDrop> = when (bot.type) {
        BotType.KICK_DROPS, BotType.TWITCH_POINTS -> claimedDrops.findAll(bot.id)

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
        val NOTHING = Loot(0, 0, 0, 0, XpParts(0, 0, 0, 0))
        val VISIT_EVERY: Duration = Duration.ofMinutes(5)
        const val VISITS_PER_DAY = 10
        const val VISIT_XP = 2
    }
}
