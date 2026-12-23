package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ForbiddenException
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.mock.web.MockHttpServletRequest
import java.net.URI
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Path checks that normally Spring Security's firewall already takes care of. */
class BotUiAccessTest {
    private val ports = BotPorts().apply { set("one", PORT) }
    private val access = BotUiAccess(FakeTokenService(), ports, BotUiProperties(80, Duration.ZERO))

    @ParameterizedTest
    @ValueSource(
        strings = [
            "/api/instances/one/ui/..", "/api/instances/one/ui/a/../b", "/api/instances/one/ui/%2E./b",
            "/api/instances/one/ui/a%2Fb", "/api/instances/one/ui/a%5cb", "/api/instances/one/ui\\b",
            "/api/instances/%6fne/ui/", "/api/instances/two/ui/", "/api/instances/one/ui@other.test/",
        ],
    )
    fun `suspicious paths are rejected`(path: String) {
        assertFailsWith<BadRequestException> { access.authorize("one", request(path)) }
    }

    @Test
    fun `host is always the bot`() {
        val target = access.authorize("one", request("/api/instances/one/ui//other.test/a", "b=http://other.test"))
        assertEquals(URI("http://127.0.0.1:$PORT//other.test/a?b=http://other.test"), target.httpUri)
        assertEquals("127.0.0.1", target.webSocketUri.host)
    }

    @Test
    fun `only the port of the web UIs lets them in`() {
        access.requireOwnPort(request("/", host = "panel.test:80"))
        listOf("panel.test:8000", "[::1]:8000").forEach {
            assertFailsWith<ForbiddenException>(it) { access.requireOwnPort(request("/", host = it)) }
        }
        val none = BotUiAccess(FakeTokenService(), ports, BotUiProperties(null, Duration.ZERO))
        assertFailsWith<ForbiddenException> { none.requireOwnPort(request("/")) }
    }

    @Test
    fun `permission ends with the bot`() {
        val isAllowed = access.permission("one", request("/"))
        assertTrue(isAllowed())
        ports.clear()
        assertFalse(isAllowed())
        assertFalse(access.permission("one", MockHttpServletRequest())())
    }

    private fun request(path: String, query: String? = null, host: String = "panel.test") = MockHttpServletRequest(
        "GET",
        path,
    ).apply {
        contextPath = "/api"
        addHeader("Host", host)
        queryString = query
        setCookies(Cookie(BotUiAccess.COOKIE_NAME, FakeTokenService.uiToken("one")))
    }

    private companion object {
        const val PORT = 5000
    }
}
