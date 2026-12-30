package io.github.cptobvs.lootpanel.game

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameRulesTest {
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
