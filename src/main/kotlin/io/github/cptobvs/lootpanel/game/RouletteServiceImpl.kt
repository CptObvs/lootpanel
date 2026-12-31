package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

/** One change after the other, each in its own transaction, so that all users see the same round. */
@Service
class RouletteServiceImpl(
    private val roulette: RouletteRepository,
    private val casino: CasinoRepository,
    private val coins: Coins,
    private val events: ApplicationEventPublisher,
    private val transaction: TransactionTemplate,
    private val users: UserRepository,
    private val clock: Clock,
) : RouletteService {
    private val changes = SlidingWindow(WINDOW, MAX_IN_WINDOW, clock)
    private val reactions = SlidingWindow(WINDOW, MAX_REACTIONS, clock)
    private var version = clock.millis()
    private var lastSpin: RouletteSpin? = null

    /** Saves asking the database every second. After a restart there may be bets. */
    @Volatile private var isOpen = true

    @Synchronized
    override fun table(): RouletteTable = table(version, roulette.findBets(), lastSpin)

    @Synchronized
    override fun bet(userId: String, request: RouletteRequest): RouletteTable {
        val bets = request.bets
        if (!bets.all { Roulette.isValid(it.field, it.pick) }) throw BadRequestException("Not a valid bet")
        if (changes.add(userId) > MAX_IN_WINDOW) throw TooManyRequestsException("Too many bets. Wait a moment.")
        return change {
            val before = roulette.findBets().find { it.player.userId == userId }
            // Whoever is ready has bet before. Otherwise the round has just ended, and this would pay for another one.
            if (before == null && request.ready && bets.isNotEmpty()) {
                throw ConflictException("The wheel has already turned")
            }
            if (before != null) {
                roulette.deleteBets(userId)
                coins.add(userId, CoinSource.ROULETTE, before.stake)
            }
            if (bets.isNotEmpty()) {
                coins.spend(userId, CoinSource.ROULETTE, bets.sumOf(RouletteBet::amount))
                roulette.addBets(userId, bets, request.ready, before?.placedAt ?: clock.instant())
            }
            val placed = roulette.findBets()
            if (placed.isNotEmpty() && placed.all { it.player.ready }) spin(placed) else null
        }
    }

    override fun react(userId: String, reaction: Reaction) {
        if (reactions.add(userId) > MAX_REACTIONS) throw TooManyRequestsException("Too many reactions. Wait a moment.")
        events.publishEvent(RouletteReaction(userId, users.findById(userId).orElseThrow().username, reaction))
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.SECONDS)
    override fun spinWhenDue() {
        if (isOpen) spinIfDue()
    }

    @Synchronized
    private fun spinIfDue() {
        val placed = roulette.findBets()
        isOpen = placed.isNotEmpty()
        if (isOpen && closesAt(placed) <= clock.instant()) {
            val _ = change { spin(roulette.findBets()) }
        }
    }

    /** What [action] returns is the spin that has ended the round, null while it is still open. */
    private fun change(action: () -> RouletteSpin?): RouletteTable {
        val table = transaction.execute {
            val spin = action()
            table(version + 1, roulette.findBets(), spin ?: lastSpin).also { events.publishEvent(RouletteChanged(it)) }
        }
        version = table.version
        lastSpin = table.lastSpin
        isOpen = table.players.isNotEmpty()
        return table
    }

    private fun spin(placed: List<PlacedBets>): RouletteSpin {
        val now = clock.instant()
        val number = Roulette.spin()
        val results = placed.map { (player, stake) ->
            val won = player.bets.filter { Roulette.wins(it.field, it.pick, number) }
                .sumOf { it.amount * (it.field.payout + 1) }
            RouletteResult(player.userId, player.username, player.flair, player.nameColor, stake, won)
        }
        results.sortedBy(RouletteResult::userId).forEach {
            coins.add(it.userId, CoinSource.ROULETTE, it.won)
            casino.addBigWin(it.userId, CasinoGame.ROULETTE, it.won - it.stake, now)
        }
        val spin = RouletteSpin(UUID.randomUUID().toString(), number, results.sortedByDescending { it.won - it.stake })
        roulette.deleteAllBets()
        roulette.deleteSpinsBefore(now - KEEP_SPINS)
        roulette.addSpin(spin.id, number, now)
        return spin
    }

    private fun table(version: Long, placed: List<PlacedBets>, lastSpin: RouletteSpin?) = RouletteTable(
        version = version,
        closesInMs = if (placed.isEmpty()) {
            null
        } else {
            Duration.between(clock.instant(), closesAt(placed)).toMillis().coerceAtLeast(0)
        },
        players = placed.map(PlacedBets::player),
        lastSpin = lastSpin,
        numbers = roulette.findNumbers(SHOWN_NUMBERS),
    )

    private fun closesAt(placed: List<PlacedBets>): Instant = placed.minOf(PlacedBets::placedAt) + ROUND

    private companion object {
        val ROUND: Duration = Duration.ofMinutes(1)
        const val SHOWN_NUMBERS = 10
        val KEEP_SPINS: Duration = Duration.ofDays(7)
        const val MAX_IN_WINDOW = 40
        const val MAX_REACTIONS = 12
        val WINDOW: Duration = Duration.ofSeconds(30)
    }
}
