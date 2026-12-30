package io.github.cptobvs.lootpanel.game

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import java.security.SecureRandom

enum class BlackjackResult(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** 21 with the first two cards. Pays one and a half times the bet. */
    BLACKJACK("blackjack"),
    WON("won"),
    DRAW("draw"),
    LOST("lost"),
}

/**
 * Cards are a rank and a suit, such as "10H" or "AS".
 *
 * @property deck what is left, the next card first
 * @property result null while the player may draw
 */
data class BlackjackRound(
    val deck: List<String>,
    val player: List<String>,
    val dealer: List<String>,
    val bet: Long,
    val result: BlackjackResult? = null,
) {
    /** What the player gets back, with the bet. */
    val payout: Long
        get() = when (result) {
            BlackjackResult.BLACKJACK -> bet * 5 / 2
            BlackjackResult.WON -> bet * 2
            BlackjackResult.DRAW -> bet
            BlackjackResult.LOST, null -> 0
        }
}

/** One fresh deck each round. The dealer draws until 17. */
object Blackjack {
    private const val GOAL = 21
    private const val DEALER_STANDS = 17
    private const val ACE = "A"
    private const val ACE_EXTRA = 10
    private val RANKS = (2..10).map(Int::toString) + listOf("J", "Q", "K", ACE)
    private val DECK = "SHDC".flatMap { suit -> RANKS.map { "$it$suit" } }
    private val random = SecureRandom()

    fun deal(bet: Long, deck: List<String> = DECK.shuffled(random)): BlackjackRound {
        val round = BlackjackRound(deck.drop(4), listOf(deck[0], deck[2]), listOf(deck[1], deck[3]), bet)
        return when {
            total(round.player) < GOAL -> round
            total(round.dealer) == GOAL -> round.copy(result = BlackjackResult.DRAW)
            else -> round.copy(result = BlackjackResult.BLACKJACK)
        }
    }

    fun hit(round: BlackjackRound): BlackjackRound {
        val next = round.copy(deck = round.deck.drop(1), player = round.player + round.deck.first())
        val total = total(next.player)
        return when {
            total > GOAL -> next.copy(result = BlackjackResult.LOST)
            total == GOAL -> stand(next)
            else -> next
        }
    }

    fun stand(round: BlackjackRound): BlackjackRound {
        var end = round
        while (total(end.dealer) < DEALER_STANDS) {
            end = end.copy(deck = end.deck.drop(1), dealer = end.dealer + end.deck.first())
        }
        val player = total(end.player)
        val dealer = total(end.dealer)
        return end.copy(
            result = when {
                // Only the dealer can have one here, and it beats every other 21.
                dealer == GOAL && end.dealer.size == 2 -> BlackjackResult.LOST

                dealer > GOAL || player > dealer -> BlackjackResult.WON

                player == dealer -> BlackjackResult.DRAW

                else -> BlackjackResult.LOST
            },
        )
    }

    /** One more card for twice the bet. */
    fun double(round: BlackjackRound): BlackjackRound {
        val next = hit(round.copy(bet = round.bet * 2))
        return if (next.result == null) stand(next) else next
    }

    fun canDouble(round: BlackjackRound) = round.result == null && round.player.size == 2

    /** An ace counts 11 as long as that is not too much. */
    fun total(cards: List<String>): Int {
        val ranks = cards.map { it.dropLast(1) }
        val low = ranks.sumOf { it.toIntOrNull() ?: if (it == ACE) 1 else 10 }
        return if (ACE in ranks && low + ACE_EXTRA <= GOAL) low + ACE_EXTRA else low
    }
}
