package io.github.cptobvs.lootpanel.system

import org.junit.jupiter.api.Test
import org.springframework.util.unit.DataSize
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerMemoryTest {
    private fun hasRoom(megabytes: Long, starting: Int) =
        ServerMemory.hasRoom(DataSize.ofMegabytes(megabytes).toBytes(), starting)

    @Test
    fun `leaves memory for the server and for bots that are just starting`() {
        assertTrue(hasRoom(650, starting = 0))
        assertFalse(hasRoom(649, starting = 0))
        assertFalse(hasRoom(650, starting = 1))
        assertTrue(ServerMemory.hasRoom(null, starting = 5))
    }
}
