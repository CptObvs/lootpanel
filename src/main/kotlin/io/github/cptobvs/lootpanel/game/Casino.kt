package io.github.cptobvs.lootpanel.game

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.coin.CoinChange
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.leaderboard.UserExperience
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor

const val MIN_BET = 1L
const val MAX_BET = 5_000L

enum class CasinoGame(
    @get:JsonValue override val value: String,
) : NamedValue {
    ROULETTE("roulette"),
    BLACKJACK("blackjack"),
}

/** What users can show each other at a table. */
enum class Reaction(
    @get:JsonValue override val value: String,
) : NamedValue {
    HEART("heart"),
    CROWN("crown"),
    GHOST("ghost"),
}

data class ReactionRequest(val reaction: Reaction)

data class TableReactionRequest(val game: CasinoGame, val reaction: Reaction)

/** Only for those who are looking right now, nobody keeps it. */
data class TableReaction(val game: CasinoGame, val userId: String, val username: String, val reaction: Reaction)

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
    val experience: UserExperience,
    val changes: List<CoinChange>,
    val wins: List<BigWin>,
)
