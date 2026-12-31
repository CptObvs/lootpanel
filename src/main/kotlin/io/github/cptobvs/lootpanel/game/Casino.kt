package io.github.cptobvs.lootpanel.game

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.coin.CoinChange
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor

const val MIN_BET = 1L
const val MAX_BET = 500L

enum class CasinoGame(
    @get:JsonValue override val value: String,
) : NamedValue {
    ROULETTE("roulette"),
    BLACKJACK("blackjack"),
}

data class BigWin(
    val username: String,
    val flair: Flair?,
    val nameColor: NameColor?,
    val game: CasinoGame,
    val amount: Long,
)

/**
 * @property changes of the last 30 days, by day and source
 * @property wins the biggest of all users in the last seven days
 */
data class CasinoResponse(
    val coins: Long,
    val changes: List<CoinChange>,
    val wins: List<BigWin>,
)
