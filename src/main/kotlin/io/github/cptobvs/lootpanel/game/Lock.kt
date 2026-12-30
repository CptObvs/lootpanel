package io.github.cptobvs.lootpanel.game

import java.security.SecureRandom

/**
 * @property placed symbols in the right place
 * @property misplaced symbols that belong somewhere else
 */
data class LockHint(val placed: Int, val misplaced: Int)

/** A code of symbols, the same for everyone on one day. A symbol can appear more than once. */
object Lock {
    const val LENGTH = 4
    const val SYMBOLS = 6
    const val GUESSES = 7
    private val random = SecureRandom()

    /** Each symbol is a digit, from 0. */
    fun newCode() = List(LENGTH) { random.nextInt(SYMBOLS) }.joinToString("")

    fun isValid(guess: String) = guess.length == LENGTH && guess.all { it in '0' until '0' + SYMBOLS }

    fun hint(code: String, guess: String): LockHint {
        val placed = code.indices.count { code[it] == guess[it] }
        val common = code.toSet().sumOf { symbol -> minOf(code.count { it == symbol }, guess.count { it == symbol }) }
        return LockHint(placed, common - placed)
    }
}
