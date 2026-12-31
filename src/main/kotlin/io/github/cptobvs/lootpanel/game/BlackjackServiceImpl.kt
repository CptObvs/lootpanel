package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

/** One change after the other, each in its own transaction, so that all users see the same table. */
@Service
class BlackjackServiceImpl(
    private val blackjack: BlackjackRepository,
    private val casino: CasinoRepository,
    private val coins: Coins,
    private val events: ApplicationEventPublisher,
    private val transaction: TransactionTemplate,
    private val clock: Clock,
) : BlackjackService {
    private data class Ended(val round: BlackjackRound, val at: Instant)

    private val bets = SlidingWindow(WINDOW, MAX_IN_WINDOW, clock)
    private var version = clock.millis()
    private var last: Ended? = null

    /** Saves asking the database every second. After a restart there may be players. */
    @Volatile private var isOpen = true

    @Synchronized
    override fun table(): BlackjackTable = table(version, last)

    @Synchronized
    override fun bet(userId: String, bet: Long) = change {
        // Everybody sees every round.
        if (bets.add(userId) > MAX_IN_WINDOW) throw TooManyRequestsException("Too many bets. Wait a moment.")
        val players = blackjack.findPlayers()
        if (players.any { it.userId == userId }) throw ConflictException("Finish your round first")
        if (players.size >= SEATS) throw ConflictException("The table is full")
        coins.spend(userId, CoinSource.BLACKJACK, bet)
        blackjack.addSeat(userId, bet, clock.instant())
        startIfDue()
    }

    @Synchronized
    override fun hit(userId: String) = play(userId) { player, deck ->
        val cards = player.cards + deck.first()
        player.copy(cards = cards, done = Blackjack.isOver(cards))
    }

    @Synchronized
    override fun stand(userId: String) = play(userId) { player, _ -> player.copy(done = true) }

    @Synchronized
    override fun double(userId: String) = play(userId) { player, deck ->
        if (!Blackjack.canDouble(player.cards)) {
            throw ConflictException("You can only double with your first two cards")
        }
        coins.spend(userId, CoinSource.BLACKJACK, player.bet)
        player.copy(bet = player.bet * 2, cards = player.cards + deck.first(), done = true)
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.SECONDS)
    override fun goOnWhenDue() {
        if (isOpen) goOnIfDue()
    }

    @Synchronized
    private fun goOnIfDue() {
        val dealt = blackjack.findDealt()
        val players = blackjack.findPlayers()
        isOpen = dealt != null || players.isNotEmpty()
        val now = clock.instant()
        // Also when the last player was deleted.
        if (dealt != null) {
            if (dealt.movedAt + THINKING <= now || isFinished(players)) {
                val _ = change { end(dealt) }
            }
        } else if (players.isNotEmpty() && startsAt(players) <= now) {
            val _ = change { startIfDue() }
        }
    }

    private fun play(userId: String, move: (BlackjackPlayer, List<String>) -> BlackjackPlayer) = change {
        val dealt = blackjack.findDealt()
        val before = blackjack.findPlayers().find { it.userId == userId && it.cards.isNotEmpty() }
        if (dealt == null || before == null) throw NotFoundException("Game not found")
        if (before.done) throw ConflictException("This game is over")
        val after = move(before, dealt.deck)
        blackjack.saveHand(userId, after.bet, after.cards, after.done)
        val left = dealt.copy(deck = dealt.deck.drop(after.cards.size - before.cards.size), movedAt = clock.instant())
        blackjack.saveDealt(left)
        if (isFinished(blackjack.findPlayers())) end(left) else null
    }

    private fun isFinished(players: List<BlackjackPlayer>) = players.all { it.done || it.cards.isEmpty() }

    /** What [action] returns is the round that has ended, null if none has. */
    private fun change(action: () -> Ended?): BlackjackTable {
        val (table, ended) = transaction.execute {
            val ended = action() ?: last
            val table = table(version + 1, ended)
            events.publishEvent(BlackjackChanged(table))
            table to ended
        }
        version = table.version
        last = ended
        isOpen = table.players.isNotEmpty()
        return table
    }

    private fun startIfDue(): Ended? {
        val players = blackjack.findPlayers()
        val now = clock.instant()
        if (blackjack.findDealt() != null || startsAt(players) > now) return null
        val deck = ArrayDeque(Blackjack.newDeck())

        fun two() = List(2) { deck.removeFirst() }
        val hands = players.map { it to two() }
        val dealt = DealtCards(dealer = two(), deck = deck, movedAt = now)
        hands.forEach { (player, cards) ->
            blackjack.saveHand(player.userId, player.bet, cards, Blackjack.isOver(cards))
        }
        blackjack.saveDealt(dealt)
        return if (isFinished(blackjack.findPlayers())) end(dealt) else null
    }

    /** At once, unless somebody from the last round may still want to join. */
    private fun startsAt(players: List<BlackjackPlayer>): Instant {
        val ended = last ?: return Instant.MIN
        val ids = players.map(BlackjackPlayer::userId)
        return if (ended.round.players.all { it.userId in ids }) Instant.MIN else ended.at + BREAK
    }

    private fun end(dealt: DealtCards): Ended {
        val players = blackjack.findPlayers().filter { it.cards.isNotEmpty() }
        val isDealerNeeded = players.any { it.total <= Blackjack.GOAL && !Blackjack.isBlackjack(it.cards) }
        val draws = if (isDealerNeeded) Blackjack.dealerDraws(dealt.dealer, dealt.deck) else 0
        val dealer = dealt.dealer + dealt.deck.take(draws)
        val now = clock.instant()
        val results = players.map {
            val result = Blackjack.result(it.cards, dealer)
            it.copy(done = true, result = result, won = Blackjack.payout(result, it.bet))
        }
        results.sortedBy(BlackjackPlayer::userId).forEach {
            coins.add(it.userId, CoinSource.BLACKJACK, it.won)
            casino.addBigWin(it.userId, CasinoGame.BLACKJACK, it.won - it.bet, now)
        }
        blackjack.deleteRound()
        return Ended(BlackjackRound(UUID.randomUUID().toString(), dealer, Blackjack.total(dealer), results), now)
    }

    private fun table(version: Long, last: Ended?): BlackjackTable {
        val dealt = blackjack.findDealt()
        val players = blackjack.findPlayers()
        val now = clock.instant()
        val open = dealt?.dealer.orEmpty().take(1)
        val waitsUntil = last?.let { it.at + BREAK }

        fun until(time: Instant) = Duration.between(now, time).toMillis().coerceAtLeast(0)
        return BlackjackTable(
            version = version,
            startsInMs = waitsUntil?.takeIf { dealt == null && players.isNotEmpty() }?.let(::until),
            endsInMs = dealt?.let { until(it.movedAt + THINKING) },
            dealer = open,
            dealerTotal = Blackjack.total(open),
            players = players,
            lastRound = last?.round,
        )
    }

    private companion object {
        const val MAX_IN_WINDOW = 40
        val WINDOW: Duration = Duration.ofSeconds(30)
        const val SEATS = 6

        /** For those who have just played together. */
        val BREAK: Duration = Duration.ofSeconds(12)

        /** Every move gives all of them more time. */
        val THINKING: Duration = Duration.ofSeconds(30)
    }
}
