package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NotFoundException
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.time.Clock
import java.time.Duration
import java.util.UUID
import java.util.concurrent.TimeUnit

@Service
class CasinoServiceImpl(
    private val rounds: CasinoRepository,
    private val coins: Coins,
    private val json: JsonMapper,
    private val clock: Clock,
) : CasinoService {
    override fun overview(userId: String) = CasinoResponse(
        coins = coins.balance(userId),
        round = rounds.findRound(userId)?.let { response(userId, json.readValue<BlackjackRound>(it)) },
        changes = coins.changesSince(userId, coins.today().minusDays(SHOWN_DAYS - 1)),
        wins = rounds.findWins(userId, clock.instant() - SHOWN_WINS, WINS),
    )

    @Transactional
    override fun spin(userId: String, bets: List<RouletteBet>): RouletteResponse {
        if (!bets.all { Roulette.isValid(it.field, it.pick) }) throw BadRequestException("Not a valid bet")
        val stake = bets.sumOf(RouletteBet::amount)
        coins.spend(userId, CoinSource.ROULETTE, stake)
        val number = Roulette.spin()
        val won = bets.filter { Roulette.wins(it.field, it.pick, number) }.sumOf { it.amount * (it.field.payout + 1) }
        coins.add(userId, CoinSource.ROULETTE, won)
        remember(userId, CasinoGame.ROULETTE, won - stake)
        return RouletteResponse(number, won, coins.balance(userId))
    }

    @Transactional
    override fun deal(userId: String, bet: Long): BlackjackResponse {
        // First, because a second tab has to wait here.
        coins.spend(userId, CoinSource.BLACKJACK, bet)
        val last = rounds.findLockedRound(userId)?.let { json.readValue<BlackjackRound>(it) }
        if (last != null && last.result == null) throw ConflictException("Finish your round first")
        return store(userId, Blackjack.deal(bet))
    }

    @Transactional
    override fun hit(userId: String) = store(userId, Blackjack.hit(open(userId)))

    @Transactional
    override fun stand(userId: String) = store(userId, Blackjack.stand(open(userId)))

    @Transactional
    override fun double(userId: String): BlackjackResponse {
        val round = open(userId)
        if (!Blackjack.canDouble(round)) throw ConflictException("You can only double with your first two cards")
        coins.spend(userId, CoinSource.BLACKJACK, round.bet)
        return store(userId, Blackjack.double(round))
    }

    @Scheduled(initialDelay = 0, fixedDelay = 24, timeUnit = TimeUnit.HOURS)
    override fun deleteOld() = rounds.deleteWinsBefore(clock.instant() - KEEP_WINS)

    private fun open(userId: String): BlackjackRound {
        val state = rounds.findLockedRound(userId) ?: throw NotFoundException("Game not found")
        return json.readValue<BlackjackRound>(state).takeIf { it.result == null }
            ?: throw ConflictException("This game is over")
    }

    private fun store(userId: String, round: BlackjackRound): BlackjackResponse {
        rounds.saveRound(userId, json.writeValueAsString(round))
        if (round.result != null) {
            coins.add(userId, CoinSource.BLACKJACK, round.payout)
            remember(userId, CasinoGame.BLACKJACK, round.payout - round.bet)
        }
        return response(userId, round)
    }

    private fun remember(userId: String, game: CasinoGame, gain: Long) {
        if (gain >= BIG_WIN) rounds.addWin(UUID.randomUUID().toString(), userId, game, gain, clock.instant())
    }

    private fun response(userId: String, round: BlackjackRound): BlackjackResponse {
        val dealer = if (round.result == null) round.dealer.take(1) else round.dealer
        return BlackjackResponse(
            player = round.player,
            playerTotal = Blackjack.total(round.player),
            dealer = dealer,
            dealerTotal = Blackjack.total(dealer),
            bet = round.bet,
            canDouble = Blackjack.canDouble(round),
            result = round.result,
            won = round.payout,
            coins = coins.balance(userId),
        )
    }

    private companion object {
        const val SHOWN_DAYS = 30L
        const val WINS = 5
        const val BIG_WIN = 100L
        val SHOWN_WINS: Duration = Duration.ofDays(7)
        val KEEP_WINS: Duration = Duration.ofDays(30)
    }
}
