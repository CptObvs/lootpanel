package io.github.cptobvs.lootpanel.game

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CasinoRulesTest {
    private val numbers = 0..Roulette.HIGHEST

    @Test
    fun `every bet at the roulette loses one part in 37`() {
        fun returned(field: RouletteField, pick: Int?) =
            numbers.count { Roulette.wins(field, pick, it) } * (field.payout + 1)
        for (field in RouletteField.entries) {
            val pick = if (field == RouletteField.NUMBER || field == RouletteField.DOZEN) 1 else null
            assertTrue(Roulette.isValid(field, pick))
            assertEquals(Roulette.HIGHEST, returned(field, pick), field.name)
        }
        assertEquals(numbers.toList(), numbers.filter { Roulette.wins(RouletteField.NUMBER, it, it) })
        assertTrue(Roulette.wins(RouletteField.DOZEN, 3, 25))
        assertFalse(Roulette.isValid(RouletteField.NUMBER, 37))
        assertFalse(Roulette.isValid(RouletteField.DOZEN, 0))
        assertFalse(Roulette.isValid(RouletteField.NUMBER, null))
        assertFalse(Roulette.isValid(RouletteField.RED, 1))
    }

    @Test
    fun `counts aces as one or eleven`() {
        assertEquals(21, Blackjack.total(listOf("AS", "KH")))
        assertEquals(12, Blackjack.total(listOf("AS", "AH")))
        assertEquals(21, Blackjack.total(listOf("AS", "KH", "10D")))
        assertEquals(17, Blackjack.total(listOf("6S", "AH")))
    }

    private fun hand(cards: String) = cards.split(' ')

    private fun result(player: String, dealer: String) = Blackjack.result(hand(player), hand(dealer))

    @Test
    fun `compares the cards with those of the dealer`() {
        assertEquals(BlackjackResult.BLACKJACK, result("AS KS", "9H KH 2S"))
        assertEquals(BlackjackResult.DRAW, result("AS KS", "AH KH"))
        // 21 with three cards loses against a blackjack.
        assertEquals(BlackjackResult.LOST, result("5S 6S 10D", "AH KH"))
        assertEquals(BlackjackResult.WON, result("5S 6S 10D", "10H 6H 9C"))
        assertEquals(BlackjackResult.LOST, result("10S 6S KD", "10H 6H 9C"))
        assertEquals(BlackjackResult.DRAW, result("10S 8S", "9H 9D"))
        assertEquals(BlackjackResult.LOST, result("10S 7S", "9H 9D"))
        assertEquals(25, Blackjack.payout(BlackjackResult.BLACKJACK, 10))
        assertEquals(0, Blackjack.payout(BlackjackResult.LOST, 10))
    }

    @Test
    fun `the dealer draws until 17`() {
        assertEquals(0, Blackjack.dealerDraws(hand("10H 7H"), hand("2S 3S")))
        assertEquals(2, Blackjack.dealerDraws(hand("2H 3H"), hand("9S 10S 4C")))
        assertEquals(52 to 104, Blackjack.newDeck().let { it.toSet().size to it.size })
        assertTrue(Blackjack.canDouble(hand("5S 6S")))
        assertFalse(Blackjack.canDouble(hand("5S 6S 2S")))
        assertTrue(Blackjack.isOver(hand("AS KS")))
        assertTrue(Blackjack.canSplit(hand("10S KS")))
        assertTrue(Blackjack.canSplit(hand("AS AH")))
        assertFalse(Blackjack.canSplit(hand("9S KS")))
        assertEquals(BlackjackResult.WON, Blackjack.result(hand("AS KS"), hand("10H 9H"), isSplit = true))
        assertEquals(listOf(1L, 1L, 2L, 250L), listOf(1L, 20L, 21L, 5_000L).map(Blackjack::potPart))
    }
}
