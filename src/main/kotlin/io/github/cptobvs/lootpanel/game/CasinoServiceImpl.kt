package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.coin.Coins
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration
import java.util.concurrent.TimeUnit

@Service
class CasinoServiceImpl(
    private val casino: CasinoRepository,
    private val coins: Coins,
    private val clock: Clock,
) : CasinoService {
    override fun overview(userId: String) = CasinoResponse(
        coins = coins.balance(userId),
        changes = coins.changesSince(userId, coins.today().minusDays(SHOWN_DAYS - 1)),
        wins = casino.findWins(userId, clock.instant() - SHOWN_WINS, WINS),
    )

    @Scheduled(initialDelay = 0, fixedDelay = 24, timeUnit = TimeUnit.HOURS)
    override fun deleteOld() = casino.deleteWinsBefore(clock.instant() - KEEP_WINS)

    private companion object {
        const val SHOWN_DAYS = 30L
        const val WINS = 5
        val SHOWN_WINS: Duration = Duration.ofDays(7)
        val KEEP_WINS: Duration = Duration.ofDays(30)
    }
}
