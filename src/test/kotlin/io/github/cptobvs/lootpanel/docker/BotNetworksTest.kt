package io.github.cptobvs.lootpanel.docker

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class BotNetworksTest {
    @Test
    fun `finds the first free addresses`() {
        assertEquals("10.214.0.0/29", findFreeSubnet("10.214.0.0/16", listOf("172.17.0.0/16", "fd00::/80")))
        assertEquals("10.214.0.8/29", findFreeSubnet("10.214.0.0/16", listOf("10.214.0.0/29", "10.214.0.16/29")))
        assertEquals("10.214.1.0/29", findFreeSubnet("10.214.0.0/16", listOf("10.214.0.0/24")))
        assertNull(findFreeSubnet("10.214.0.0/16", listOf("10.0.0.0/8")))
        assertNull(findFreeSubnet("10.214.0.0/28", listOf("10.214.0.0/29", "10.214.0.8/29")))
        assertFailsWith<DockerException> { findFreeSubnet("many", emptyList()) }
    }
}
