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
 * The rules. Cards are a rank and a suit, such as "10H" or "AS".
 *
 * Two fresh decks each round, which are enough for a full table where everybody splits. The dealer draws until 17.
 */
object Blackjack {
    const val GOAL = 21
    private const val DEALER_STANDS = 17
    private const val ACE = "A"
    private const val ACE_EXTRA = 10
    private val RANKS = (2..10).map(Int::toString) + listOf("J", "Q", "K", ACE)
    private val DECK = "SHDC".flatMap { suit -> RANKS.map { "$it$suit" } }
    private const val DECKS = 2
    private const val POT_PART = 20
    private val random = SecureRandom()

    fun newDeck() = List(DECKS) { DECK }.flatten().shuffled(random)

    /** Nothing is left to decide. */
    fun isOver(cards: List<String>) = total(cards) >= GOAL

    fun canDouble(cards: List<String>) = cards.size == 2 && !isOver(cards)

    /** All cards that count ten are equal. */
    fun canSplit(cards: List<String>) = cards.size == 2 && total(cards.take(1)) == total(cards.drop(1))

    /** What a lost bet leaves in the pot. */
    fun potPart(bet: Long) = (bet + POT_PART - 1) / POT_PART

    /** How many cards of the [deck] the dealer takes. */
    fun dealerDraws(dealer: List<String>, deck: List<String>): Int =
        (0..deck.size).first { total(dealer + deck.take(it)) >= DEALER_STANDS }

    /** @param isSplit then 21 with two cards is nothing special */
    fun result(player: List<String>, dealer: List<String>, isSplit: Boolean = false): BlackjackResult {
        val own = total(player)
        val other = total(dealer)
        return when {
            isBlackjack(
                player,
            ) && !isSplit -> if (isBlackjack(dealer)) BlackjackResult.DRAW else BlackjackResult.BLACKJACK

            own > GOAL || isBlackjack(dealer) -> BlackjackResult.LOST

            other > GOAL || own > other -> BlackjackResult.WON

            own == other -> BlackjackResult.DRAW

            else -> BlackjackResult.LOST
        }
    }

    /** What the player gets back, with the bet. */
    fun payout(result: BlackjackResult, bet: Long): Long = when (result) {
        BlackjackResult.BLACKJACK -> bet * 5 / 2
        BlackjackResult.WON -> bet * 2
        BlackjackResult.DRAW -> bet
        BlackjackResult.LOST -> 0
    }

    /** Beats every other 21. */
    fun isBlackjack(cards: List<String>) = cards.size == 2 && total(cards) == GOAL

    /** An ace counts 11 as long as that is not too much. */
    fun total(cards: List<String>): Int {
        val ranks = cards.map { it.dropLast(1) }
        val low = ranks.sumOf { it.toIntOrNull() ?: if (it == ACE) 1 else 10 }
        return if (ACE in ranks && low + ACE_EXTRA <= GOAL) low + ACE_EXTRA else low
    }
}
