package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min

data class BlackjackRequest(
    @field:Min(MIN_BET) @field:Max(MAX_BET) val bet: Long,
)

/**
 * One hand. Whoever has split has two of them.
 *
 * @property hand 0, and 1 for the second one
 * @property bet twice as much after doubling
 * @property cards none while the seat waits for the next round
 * @property done whether the player takes no more cards
 * @property result null until the end of the round
 * @property won what came back, with the bet and the [pot]
 * @property pot the share of the pot
 */
data class BlackjackPlayer(
    val userId: String,
    val hand: Int,
    val username: String,
    val flair: Flair?,
    val nameColor: NameColor?,
    val bet: Long,
    val cards: List<String>,
    val total: Int,
    val done: Boolean,
    val result: BlackjackResult? = null,
    val won: Long = 0,
    val pot: Long = 0,
)

data class BlackjackRound(
    val id: String,
    val dealer: List<String>,
    val dealerTotal: Int,
    val players: List<BlackjackPlayer>,
)

/**
 * The one table that all users share. They all play against the same dealer and at the same time.
 *
 * @property version grows with every change, because answers and events can overtake each other
 * @property startsInMs until the cards are dealt, null unless somebody waits for that
 * @property endsInMs until the dealer goes on without those who still think, null unless a round is played
 * @property dealer only the first card, none between two rounds
 * @property pot what lost bets have left for a blackjack among several players
 * @property lastRound null after a restart
 */
data class BlackjackTable(
    val version: Long,
    val startsInMs: Long?,
    val endsInMs: Long?,
    val dealer: List<String>,
    val dealerTotal: Int,
    val players: List<BlackjackPlayer>,
    val pot: Long,
    val lastRound: BlackjackRound?,
)

data class BlackjackChanged(val table: BlackjackTable)
