package io.github.cptobvs.lootpanel.game

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import java.time.LocalDate

/** @property day so that a guess from before midnight does not count for the next lock */
data class GuessRequest(val day: LocalDate, val guess: String)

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
