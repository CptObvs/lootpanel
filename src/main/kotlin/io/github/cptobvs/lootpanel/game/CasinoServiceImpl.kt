package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.leaderboard.LeaderboardService
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration
import java.util.concurrent.TimeUnit

@Service
class CasinoServiceImpl(
    private val casino: CasinoRepository,
    private val coins: Coins,
    private val users: UserRepository,
    private val leaderboard: LeaderboardService,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : CasinoService {
    private val reactions = SlidingWindow(WINDOW, MAX_REACTIONS, clock)

    override fun overview(userId: String) = CasinoResponse(
        coins = coins.balance(userId),
        experience = leaderboard.experience(userId),
        changes = coins.changesSince(userId, coins.today().minusDays(SHOWN_DAYS - 1)),
        wins = casino.findWins(userId, clock.instant() - SHOWN_WINS, WINS),
    )

    override fun react(userId: String, request: TableReactionRequest) {
        if (reactions.add(userId) > MAX_REACTIONS) throw TooManyRequestsException("Too many reactions. Wait a moment.")
        val username = users.findById(userId).orElseThrow().username
        events.publishEvent(TableReaction(request.game, userId, username, request.reaction))
    }

    @Scheduled(initialDelay = 0, fixedDelay = 24, timeUnit = TimeUnit.HOURS)
    override fun deleteOld() = casino.deleteWinsBefore(clock.instant() - KEEP_WINS)

    private companion object {
        const val SHOWN_DAYS = 30L
        const val WINS = 5
        const val MAX_REACTIONS = 12
        val WINDOW: Duration = Duration.ofSeconds(30)
        val SHOWN_WINS: Duration = Duration.ofDays(7)
        val KEEP_WINS: Duration = Duration.ofDays(30)
    }
}
