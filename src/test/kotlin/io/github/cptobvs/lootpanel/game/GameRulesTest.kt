package io.github.cptobvs.lootpanel.game

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameRulesTest {
    /** The first two rows, without the last three columns. */
    private val chests = setOf(0, 1, 2, 3, 7, 8, 9, 10, 14, 15, 16)

    @Test
    fun `whoever finds a chest digs again`() {
        assertEquals(0, Hunt.board(HuntState(chests)).turn)
        val found = Hunt.board(HuntState(chests, listOf(0)))
        assertEquals(0, found.turn)
        assertEquals(listOf(1, 0), found.found)
        assertEquals(HuntCell(0, null), found.open[0])

        val missed = Hunt.board(HuntState(chests, listOf(0, 4)))
        assertEquals(1, missed.turn)
        assertEquals(HuntCell(null, 2), missed.open[4])
        assertEquals(HuntCell(1, null), Hunt.board(HuntState(chests, listOf(0, 4, 1))).open[1])
    }

    @Test
    fun `opens the area around a cell without chests nearby`() {
        val board = Hunt.board(HuntState(chests, listOf(48)))
        assertEquals(0, board.open.getValue(48).clue)
        assertTrue(board.open.keys.none { it in chests })
        assertEquals(49 - chests.size, board.open.size)
        assertEquals(1, board.turn)
    }

    @Test
    fun `ends with more than half of the chests`() {
        val moves = chests.toList()
        assertNull(Hunt.board(HuntState(chests, moves.take(5))).winner)
        assertEquals(0, Hunt.board(HuntState(chests, moves.take(6))).winner)
    }

    @Test
    fun `hides the chests anew each time`() {
        val games = List(20) { Hunt.start().chests }
        assertTrue(games.all { it.size == Hunt.CHESTS && it.all { cell -> cell in 0..48 } })
        assertTrue(games.toSet().size > 1)
    }

    @Test
    fun `more bots take the chest`() {
        val values = listOf(5, 4, 3, 2, 1)
        val mine = listOf(4, 3, 3, 0, 0)
        val theirs = listOf(4, 2, 0, 2, 2)
        assertEquals(7, Heist.score(values, mine, theirs))
        assertEquals(3, Heist.score(values, theirs, mine))
        assertTrue(Heist.isValid(mine))
        assertFalse(Heist.isValid(listOf(12, -2, 0, 0, 0)))
        assertFalse(Heist.isValid(listOf(9, 0, 0, 0, 0)))
        assertFalse(Heist.isValid(listOf(10)))
        // Their sum does not fit into an Int and wraps around to 10.
        assertFalse(Heist.isValid(listOf(1717986920, 1717986920, 1717986920, 1717986920, 1717986922)))
    }

    @Test
    fun `counts repeated symbols of the lock once`() {
        assertEquals(LockHint(1, 2), Lock.hint("1122", "2111"))
        assertEquals(LockHint(4, 0), Lock.hint("0123", "0123"))
        assertEquals(LockHint(0, 4), Lock.hint("0123", "3210"))
        assertEquals(LockHint(0, 0), Lock.hint("0000", "1234"))
        assertTrue(Lock.isValid(Lock.newCode()))
        assertFalse(Lock.isValid("0126"))
        assertFalse(Lock.isValid("012"))
    }
}
