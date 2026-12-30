package io.github.cptobvs.lootpanel.game

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Size
import java.time.Instant
import java.time.LocalDate

enum class Game(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** See [Hunt]. */
    HUNT("hunt"),

    /** See [Heist]. */
    HEIST("heist"),
}

enum class DuelStatus(
    @get:JsonValue override val value: String,
) : NamedValue {
    OPEN("open"),
    FINISHED("finished"),

    /** The opponent never played. */
    CANCELLED("cancelled"),
}

enum class DuelResult(
    @get:JsonValue override val value: String,
) : NamedValue {
    WON("won"),
    LOST("lost"),
    DRAW("draw"),
}

/** @property state a [HuntState] or [HeistState] as JSON */
data class Duel(
    val id: String,
    val game: Game,
    val challengerId: String,
    val opponentId: String,
    val state: String,
    val status: DuelStatus,
    val winnerId: String?,
    val changedAt: Instant,
) {
    val players get() = listOf(challengerId, opponentId)

    fun other(userId: String) = if (userId == challengerId) opponentId else challengerId
}

/** Application event for the browsers of both players. */
data class DuelChanged(val duel: Duel)

data class Player(val id: String, val username: String)

data class DuelRequest(val game: Game, val opponentId: String)

data class DigRequest(
    @field:Min(0) @field:Max(Hunt.SIZE * Hunt.SIZE - 1L) val cell: Int,
)

data class HeistRequest(
    @field:Size(min = Heist.CHESTS, max = Heist.CHESTS) val bots: List<Int>,
)

/** @property day so that a guess from before midnight does not count for the next lock */
data class GuessRequest(val day: LocalDate, val guess: String)

data class GamesResponse(val duels: List<DuelResponse>, val players: List<Player>)

/**
 * What one of the players may know.
 *
 * @property started whether the opponent has played, before that nobody can lose
 * @property result null while it is open or if it was cancelled
 */
data class DuelResponse(
    val id: String,
    val game: Game,
    val status: DuelStatus,
    val opponent: Player,
    val myTurn: Boolean,
    val started: Boolean,
    val result: DuelResult?,
    val changedAt: Instant,
    val hunt: HuntResponse?,
    val heist: HeistResponse?,
)

/** @property hidden the chests nobody has found, empty until the end */
data class HuntResponse(
    val open: List<OpenCell>,
    val myChests: Int,
    val theirChests: Int,
    val lastCell: Int?,
    val hidden: List<Int>,
)

/** @property mine whose chest it is, null without a chest */
data class OpenCell(val cell: Int, val mine: Boolean?, val clue: Int?)

/**
 * @property theirs null until both have sent their bots
 * @property earlier how the opponent has played before
 */
data class HeistResponse(
    val values: List<Int>,
    val mine: List<Int>?,
    val theirs: List<Int>?,
    val opponentReady: Boolean,
    val earlier: List<EarlierHeist>,
)

data class EarlierHeist(val values: List<Int>, val bots: List<Int>)

enum class LockStatus(
    @get:JsonValue override val value: String,
) : NamedValue {
    PLAYING("playing"),
    SOLVED("solved"),
    FAILED("failed"),
}

/**
 * @property code null while the user is still guessing
 * @property others how the others did, also only afterwards
 */
data class LockResponse(
    val day: LocalDate,
    val status: LockStatus,
    val guesses: List<LockGuess>,
    val code: String?,
    val others: List<LockScore>,
)

data class LockGuess(val guess: String, val placed: Int, val misplaced: Int)

/** @property guesses null if the lock stayed shut */
data class LockScore(val username: String, val guesses: Int?)
