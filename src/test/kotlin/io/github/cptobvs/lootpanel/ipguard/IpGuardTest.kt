package io.github.cptobvs.lootpanel.ipguard

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.common.normalizeIp
import io.github.cptobvs.lootpanel.user.UserRole
import org.junit.jupiter.api.Test
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.request.RequestPostProcessor
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IpGuardTest : IntegrationTest() {
    private fun getFrom(address: String, path: String, vararg headers: Pair<String, String>) = mvc.get(path) {
        headers.forEach { (name, value) -> header(name, value) }
        with(RequestPostProcessor { it.apply { remoteAddr = address } })
    }

    @Test
    fun `bans scanners until an admin lifts the ban`() {
        val scanner = "203.0.113.5"
        repeat(5) { getFrom(scanner, "/wp-login.php") }
        getFrom(scanner, "/health").andExpect { status { isForbidden() } }

        val admin = createUser("admin", UserRole.ADMIN)
        get("/admin/banned-ips", admin).andExpect {
            jsonPath("$[0].ip_address") { value(scanner) }
            jsonPath("$[0].hit_count") { value(5) }
        }
        delete("/admin/banned-ips/$scanner", admin).andExpect { status { isNoContent() } }
        getFrom(scanner, "/health").andExpect { status { isOk() } }
    }

    @Test
    fun `missing things at known paths are no reason for a ban`() {
        repeat(10) { getFrom("203.0.113.6", "/instances/missing") }
        repeat(10) { getFrom("203.0.113.6", "/socket.io/?EIO=4") }
        getFrom("203.0.113.6", "/health").andExpect { status { isOk() } }
    }

    @Test
    fun `other websites cannot get their visitors banned`() {
        repeat(10) { getFrom("203.0.113.7", "/x", "Sec-Fetch-Site" to "cross-site") }
        getFrom("203.0.113.7", "/health").andExpect { status { isOk() } }
    }

    @Test
    fun `admins can ban addresses and extend bans`() {
        val admin = createUser("admin", UserRole.ADMIN)
        repeat(2) {
            post("/admin/banned-ips", admin, """{"ip_address": "2001:DB8::1", "duration_hours": 2}""")
                .andExpect { status { isCreated() } }
        }
        getFrom("2001:db8:0:0:0:0:0:1", "/health").andExpect { status { isForbidden() } }
        post("/admin/banned-ips", admin, """{"ip_address": "example.org", "duration_hours": 2}""").andExpect {
            status { isBadRequest() }
        }
        get("/admin/connected-ips", admin).andExpect { status { isOk() } }
    }

    @Test
    fun `normalizes addresses`() {
        assertEquals("192.0.2.1", normalizeIp("::ffff:192.0.2.1"))
        assertEquals(normalizeIp("2001:DB8::1"), normalizeIp("2001:db8:0:0:0:0:0:1"))
        assertNull(normalizeIp("127.0.0.1"))
        assertNull(normalizeIp("::1"))
        assertNull(normalizeIp("localhost"))
    }
}
