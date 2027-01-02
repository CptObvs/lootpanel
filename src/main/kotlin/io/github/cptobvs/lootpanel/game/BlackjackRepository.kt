package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** @property deck what is left, the next card first */
data class DealtCards(val deck: List<String>, val dealer: List<String>, val movedAt: Instant)

@Repository
class BlackjackRepository(private val jdbc: JdbcClient) {
    /** The first one first. */
    fun findPlayers(): List<BlackjackPlayer> = jdbc.sql(
        """
        SELECT user_id, hand, username, flair, name_color, bet, cards, done
        FROM blackjack_hands JOIN users ON users.id = user_id ORDER BY placed_at, user_id, hand
        """,
    ).query { row, _ ->
        val cards = split(row.getString("cards"))
        BlackjackPlayer(
            userId = row.getString("user_id"),
            hand = row.getInt("hand"),
            username = row.getString("username"),
            flair = row.getString("flair")?.let(Flair::valueOf),
            nameColor = row.getString("name_color")?.let(NameColor::valueOf),
            bet = row.getLong("bet"),
            cards = cards,
            total = Blackjack.total(cards),
            done = row.getBoolean("done"),
        )
    }.list()

    fun addSeat(userId: String, bet: Long, time: Instant) {
        jdbc.sql(
            "INSERT INTO blackjack_hands (user_id, hand, bet, cards, done, placed_at) VALUES (?, 0, ?, '', FALSE, ?)",
        )
            .params(userId, bet, time.atOffset(ZoneOffset.UTC)).update()
    }

    fun saveHand(hand: BlackjackPlayer) {
        jdbc.sql("UPDATE blackjack_hands SET bet = ?, cards = ?, done = ? WHERE user_id = ? AND hand = ?")
            .params(hand.bet, hand.cards.joinToString(" "), hand.done, hand.userId, hand.hand).update()
    }

    /** Next to the first hand of the same user. */
    fun addSecondHand(hand: BlackjackPlayer) {
        jdbc.sql(
            """
            INSERT INTO blackjack_hands (user_id, hand, bet, cards, done, placed_at)
            SELECT user_id, 1, ?, ?, ?, placed_at FROM blackjack_hands WHERE user_id = ? AND hand = 0
            """,
        ).params(hand.bet, hand.cards.joinToString(" "), hand.done, hand.userId).update()
    }

    fun pot(): Long = jdbc.sql("SELECT coins FROM blackjack_pot").query(Long::class.java).single()

    fun changePot(amount: Long) {
        jdbc.sql("UPDATE blackjack_pot SET coins = coins + ?").param(amount).update()
    }

    fun findDealt(): DealtCards? = jdbc.sql("SELECT deck, dealer, moved_at FROM blackjack_round").query { row, _ ->
        DealtCards(
            deck = split(row.getString("deck")),
            dealer = split(row.getString("dealer")),
            movedAt = row.getObject("moved_at", OffsetDateTime::class.java).toInstant(),
        )
    }.optional().orElse(null)

    fun saveDealt(cards: DealtCards) {
        deleteDealt()
        jdbc.sql("INSERT INTO blackjack_round (deck, dealer, moved_at) VALUES (?, ?, ?)")
            .params(
                cards.deck.joinToString(" "),
                cards.dealer.joinToString(" "),
                cards.movedAt.atOffset(ZoneOffset.UTC),
            )
            .update()
    }

    private fun deleteDealt() {
        jdbc.sql("DELETE FROM blackjack_round").update()
    }

    /** Those who wait for the next round keep their seats. */
    fun deleteRound() {
        deleteDealt()
        jdbc.sql("DELETE FROM blackjack_hands WHERE cards <> ''").update()
    }

    private fun split(cards: String) = cards.split(' ').filter(String::isNotEmpty)
}
