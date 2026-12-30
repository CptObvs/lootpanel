package io.github.cptobvs.lootpanel.game

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.coin.CoinChange
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min

const val MIN_BET = 1L
const val MAX_BET = 500L

enum class CasinoGame(
    @get:JsonValue override val value: String,
) : NamedValue {
    ROULETTE("roulette"),
    BLACKJACK("blackjack"),
}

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

data class BigWin(
    val username: String,
    val flair: Flair?,
    val nameColor: NameColor?,
    val game: CasinoGame,
    val amount: Long,
)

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
