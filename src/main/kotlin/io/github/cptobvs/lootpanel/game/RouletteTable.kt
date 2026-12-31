package io.github.cptobvs.lootpanel.game

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Size

private const val MAX_FIELDS = 20

/** @property pick the number, or which dozen from 1 to 3. Null for all other fields. */
data class RouletteBet(
    val field: RouletteField,
    val pick: Int?,
    @field:Min(MIN_BET) @field:Max(MAX_BET) val amount: Long,
)

/**
 * @property bets all of the user in this round, none to step back
 * @property ready whether the user does not want to wait for others, only for bets that are on the table already
 */
data class RouletteRequest(
    @field:Size(max = MAX_FIELDS) val bets: List<
        @Valid
        RouletteBet,
    >,
    val ready: Boolean,
)

data class RoulettePlayer(
    val userId: String,
    val username: String,
    val flair: Flair?,
    val nameColor: NameColor?,
    val bets: List<RouletteBet>,
    val ready: Boolean,
)

/** @property won what came back, with the bets that won */
data class RouletteResult(
    val userId: String,
    val username: String,
    val flair: Flair?,
    val nameColor: NameColor?,
    val stake: Long,
    val won: Long,
)

data class RouletteSpin(val id: String, val number: Int, val results: List<RouletteResult>)

/**
 * The one table that all users share.
 *
 * @property version grows with every change, because answers and events can overtake each other
 * @property closesInMs until the wheel turns by itself, null while nobody has bet
 * @property players those who have bet in this round
 * @property lastSpin null after a restart
 * @property numbers the latest ones, the newest first
 */
data class RouletteTable(
    val version: Long,
    val closesInMs: Long?,
    val players: List<RoulettePlayer>,
    val lastSpin: RouletteSpin?,
    val numbers: List<Int>,
)

data class RouletteChanged(val table: RouletteTable)

/** What users can show each other at the table. */
enum class Reaction(
    @get:JsonValue override val value: String,
) : NamedValue {
    HEART("heart"),
    CROWN("crown"),
    GHOST("ghost"),
}

data class ReactionRequest(val reaction: Reaction)

/** Only for those who are looking right now, nobody keeps it. */
data class RouletteReaction(val userId: String, val username: String, val reaction: Reaction)
