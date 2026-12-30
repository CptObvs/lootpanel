package io.github.cptobvs.lootpanel.game

import java.security.SecureRandom

/** @property chests where they are hidden, which nobody may learn before the end */
data class HuntState(val chests: Set<Int>, val moves: List<Int> = emptyList())

/**
 * @property open what the players see: for a chest who found it, otherwise how many chests are around the cell
 * @property found chests of the player who starts and of the other one
 * @property turn 0 for the player who starts, 1 for the other one
 */
data class HuntBoard(val open: Map<Int, HuntCell>, val found: List<Int>, val turn: Int) {
    /** The first one with more than half of the chests. */
    val winner: Int? get() = found.indexOfFirst { it > Hunt.CHESTS / 2 }.takeIf { it >= 0 }
}

/** Either [finder] or [clue] is set. */
data class HuntCell(val finder: Int?, val clue: Int?)

/** Minesweeper turned around: two players dig for chests, and whoever finds one digs again. */
object Hunt {
    const val SIZE = 7

    /** Odd, so that nobody can draw. */
    const val CHESTS = 11
    private val random = SecureRandom()

    fun start() = HuntState((0 until SIZE * SIZE).shuffled(random).take(CHESTS).toSet())

    /** The board is never stored, only what leads to it. */
    fun board(state: HuntState): HuntBoard {
        val open = mutableMapOf<Int, HuntCell>()
        val found = mutableListOf(0, 0)
        var turn = 0
        for (cell in state.moves) {
            if (cell in state.chests) {
                open[cell] = HuntCell(turn, null)
                found[turn]++
            } else {
                reveal(cell, state.chests, open)
                turn = 1 - turn
            }
        }
        return HuntBoard(open, found, turn)
    }

    /** Without a chest around, the neighbours are open, too. */
    private fun reveal(first: Int, chests: Set<Int>, open: MutableMap<Int, HuntCell>) {
        val waiting = ArrayDeque(listOf(first))
        while (waiting.isNotEmpty()) {
            val cell = waiting.removeFirst()
            if (cell in open) continue
            val around = around(cell)
            val clue = around.count { it in chests }
            open[cell] = HuntCell(null, clue)
            if (clue == 0) waiting += around
        }
    }

    private fun around(cell: Int): List<Int> {
        val row = cell / SIZE
        val column = cell % SIZE
        return (row - 1..row + 1).flatMap { r -> (column - 1..column + 1).map { c -> r to c } }
            .filter { (r, c) -> r in 0 until SIZE && c in 0 until SIZE && (r != row || c != column) }
            .map { (r, c) -> r * SIZE + c }
    }
}
