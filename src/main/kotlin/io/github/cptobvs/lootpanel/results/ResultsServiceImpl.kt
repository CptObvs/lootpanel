package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.cover.CoverRequest
import io.github.cptobvs.lootpanel.cover.CoverService
import io.github.cptobvs.lootpanel.cover.simplified
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.instance.MissingStreamers
import io.github.cptobvs.lootpanel.steam.SteamClaimRepository
import io.github.cptobvs.lootpanel.store.StoreRepository
import io.github.cptobvs.lootpanel.store.StoreService
import io.github.cptobvs.lootpanel.user.CurrentUser
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

@Service
class ResultsServiceImpl(
    private val instances: InstanceService,
    private val covers: CoverService,
    private val pointsReader: PointsReader,
    private val pointsHistory: PointsHistoryRepository,
    private val pointsGoals: PointsGoalRepository,
    private val missingStreamers: MissingStreamers,
    private val dropsReader: DropsReader,
    private val claimedDrops: ClaimedDropRepository,
    private val redeemedCodes: RedeemedCodeRepository,
    private val properties: AppProperties,
    private val clock: Clock,
    private val gamesReader: GamesReader,
    private val steamClaims: SteamClaimRepository,
    private val stores: StoreService,
    private val storeAccounts: StoreRepository,
) : ResultsService {
    override fun points(instanceId: String, user: CurrentUser): PointsResponse {
        val instance = instances.require(instanceId, user)
        instance.requireType(BotType.TWITCH_POINTS)
        val isRunning = instance.status == InstanceStatus.RUNNING
        val current = pointsReader.read(instanceId)

        val today = LocalDate.now(clock.withZone(properties.bots.timezone))
        val changes = pointsHistory.changesSince(instanceId, today.minusDays(CHART_DAYS - 1))
        val goals = pointsGoals.findAll(instanceId)
        val byStreamer = changes.groupBy(PointsChange::streamer)
        val byDay = changes.groupBy(PointsChange::day)
        val days = (CHART_DAYS - 1 downTo 0).map(today::minusDays)
        return PointsResponse(
            streamers = instance.streamers.map { name ->
                val now = current.streamers[name.lowercase()]
                val changed = byStreamer[name.lowercase()].orEmpty()
                StreamerPoints(
                    name = name,
                    online = isRunning && now?.online == true,
                    missing = name in missingStreamers,
                    points = now?.points?.takeIf { it > 0 },
                    today = changed.filter { it.day == today }.sumOf(PointsChange::change),
                    days = days.map { day -> changed.filter { it.day == day }.sumOf(PointsChange::change) },
                    goal = goals[name.lowercase()]?.let {
                        GoalProgress(it.title, it.cost, daysUntil(it.cost - (now?.points ?: 0), changed, today))
                    },
                )
            },
            days = days.map { day ->
                DayPoints(day, byDay[day].orEmpty().sumOf(PointsChange::change))
            },
            earned = current.earned.filterValues { it != 0L }
                .map { (source, points) -> EarnedPoints(source, points) }
                .sortedByDescending(EarnedPoints::points),
        )
    }

    /** Spent points do not make a bot slower. */
    private fun daysUntil(missing: Long, changes: List<PointsChange>, today: LocalDate): Int? {
        if (missing <= 0 || changes.isEmpty()) return null
        val days = ChronoUnit.DAYS.between(changes.minOf(PointsChange::day), today) + 1
        val perDay = changes.sumOf { it.change.coerceAtLeast(0) }.toDouble() / days
        return ceil(missing / perDay).takeIf { it <= MAX_FORECAST_DAYS }?.toInt()
    }

    override fun drops(instanceId: String, user: CurrentUser): List<ClaimedDrop> {
        val instance = instances.require(instanceId, user)
        if (instance.type in DROPS_IN_DATABASE) return claimedDrops.findAll(instanceId)
        instance.requireType(BotType.TWITCH_DROPS)
        return dropsReader.read(instanceId)
    }

    override fun freeGames(instanceId: String, user: CurrentUser): FreeGamesResponse {
        val result = readGames(instanceId, user)
        val redeemed = redeemedCodes.findAll(instanceId)
        // A game with a code only belongs to the user once the code is redeemed.
        val owned = result.games.filter { it.state != GameState.OPEN && (it.code == null || it.code in redeemed) }
            .groupBy { it.title.simplified() }
        return result.copy(
            games = result.games.map {
                it.copy(coverUrl = coverUrl(it), redeemed = it.code in redeemed, ownedAt = ownedAt(it, owned))
            },
        )
    }

    /** The names of the same game differ between stores. */
    private fun ownedAt(game: FreeGame, owned: Map<String, List<FreeGame>>): GameStore? {
        val title = game.title.simplified()
        // Nothing is left of titles in other scripts.
        if (game.code == null || title.isEmpty()) return null
        return owned[title]?.find { it.store != game.store }?.store
    }

    override fun markCode(instanceId: String, request: RedeemedCodeRequest, user: CurrentUser) {
        if (readGames(instanceId, user).games.none {
                it.code == request.code
            }
        ) {
            throw NotFoundException("Code not found")
        }
        if (request.redeemed) {
            redeemedCodes.add(instanceId, request.code)
        } else {
            redeemedCodes.remove(instanceId, request.code)
        }
    }

    private fun readGames(instanceId: String, user: CurrentUser): FreeGamesResponse {
        val instance = instances.require(instanceId, user)
        if (instance.type == BotType.STEAM) {
            return FreeGamesResponse(accounts = emptyList(), games = steamClaims.findAll(instanceId))
        }
        instance.requireType(BotType.GAMES)
        val fromBot = gamesReader.read(instanceId)
        val own = stores.games(instanceId)
        val accounts = storeAccounts.findAll(instanceId).map { StoreAccount(it.store, it.displayName) }
        return FreeGamesResponse(
            accounts = accounts + fromBot.accounts.filter { old -> accounts.none { it.store == old.store } },
            games = merge(own, fromBot.games),
        )
    }

    /** A store may first have been one of the bot's browser. What was claimed counts more than a later look. */
    private fun merge(own: List<FreeGame>, fromBot: List<FreeGame>): List<FreeGame> {
        fun List<FreeGame>.find(game: FreeGame) = find { it.store == game.store && it.title == game.title }
        val news = own.filter { (fromBot.find(it)?.state ?: GameState.OPEN) == GameState.OPEN }
        return (news + fromBot.filter { news.find(it) == null }).sortedByDescending { it.time ?: Instant.MIN }
    }

    private fun coverUrl(game: FreeGame) = covers.pathFor(CoverRequest(game.store, game.title, game.url))

    private companion object {
        const val CHART_DAYS = 30L
        const val MAX_FORECAST_DAYS = 365
        val DROPS_IN_DATABASE = setOf(BotType.KICK_DROPS, BotType.TWITCH_POINTS)
    }
}
