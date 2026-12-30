package io.github.cptobvs.lootpanel.game

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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

    /** The first four cards go to player, dealer, player, dealer. */
    private fun deal(vararg cards: String) = Blackjack.deal(10, cards.toList())

    @Test
    fun `pays blackjack at once`() {
        val round = deal("AS", "9H", "KS", "KH")
        assertEquals(BlackjackResult.BLACKJACK, round.result)
        assertEquals(25, round.payout)
        assertEquals(BlackjackResult.DRAW, deal("AS", "AH", "KS", "KH").result)
    }

    @Test
    fun `plays a round to the end`() {
        val start = deal("5S", "10H", "6S", "6H", "10D", "9C", "2C")
        assertNull(start.result)
        // 21 needs no further decision: the dealer takes 9 on 16 and is out.
        val won = Blackjack.hit(start)
        assertEquals(BlackjackResult.WON, won.result)
        assertEquals(3, won.dealer.size)
        assertEquals(20, won.payout)

        val doubled = Blackjack.double(start)
        assertEquals(40, doubled.payout)
        assertFalse(Blackjack.canDouble(doubled))

        assertEquals(BlackjackResult.LOST, Blackjack.hit(deal("10S", "9H", "6S", "9D", "KD")).result)
        assertEquals(BlackjackResult.DRAW, Blackjack.stand(deal("10S", "9H", "8S", "9D")).result)
        assertEquals(BlackjackResult.LOST, Blackjack.stand(deal("10S", "AH", "8S", "KD")).result)
    }

    @Test
    fun `21 with three cards loses against a blackjack`() =
        assertEquals(BlackjackResult.LOST, Blackjack.hit(deal("5S", "AH", "6S", "KH", "10D")).result)
}
