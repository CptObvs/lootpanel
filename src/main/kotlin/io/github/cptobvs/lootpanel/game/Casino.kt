package io.github.cptobvs.lootpanel.game

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.coin.CoinChange
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.user.Flair
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Size

const val MIN_BET = 1L
const val MAX_BET = 500L
private const val MAX_FIELDS = 20

enum class CasinoGame(
    @get:JsonValue override val value: String,
) : NamedValue {
    ROULETTE("roulette"),
    BLACKJACK("blackjack"),
}

/** @property pick the number, or which dozen from 1 to 3. Null for all other fields. */
data class RouletteBet(
    val field: RouletteField,
    val pick: Int?,
    @field:Min(MIN_BET) @field:Max(MAX_BET) val amount: Long,
)

data class RouletteRequest(
    @field:Size(min = 1, max = MAX_FIELDS) @field:Valid val bets: List<RouletteBet>,
)

/**
 * @property won what came back, with the bets that won
 * @property coins the balance afterwards
 */
data class RouletteResponse(val number: Int, val won: Long, val coins: Long)

data class BlackjackRequest(
    @field:Min(MIN_BET) @field:Max(MAX_BET) val bet: Long,
)

/**
 * @property dealer only the first card while the user may still draw
 * @property result null while the user may still draw
 * @property won what came back, with the bet
 * @property coins the balance
 */
data class BlackjackResponse(
    val player: List<String>,
    val playerTotal: Int,
    val dealer: List<String>,
    val dealerTotal: Int,
    val bet: Long,
    val canDouble: Boolean,
    val result: BlackjackResult?,
    val won: Long,
    val coins: Long,
)

data class BigWin(val username: String, val flair: Flair?, val game: CasinoGame, val amount: Long)

/**
 * @property round the current or latest one of blackjack, null before the first
 * @property changes of the last 30 days, by day and source
 * @property wins the biggest of all users in the last seven days
 */
data class CasinoResponse(
    val coins: Long,
    val round: BlackjackResponse?,
    val changes: List<CoinChange>,
    val wins: List<BigWin>,
)
