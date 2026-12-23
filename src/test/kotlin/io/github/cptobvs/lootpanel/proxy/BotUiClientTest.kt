package io.github.cptobvs.lootpanel.proxy

import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.io.IOException
import java.net.http.HttpConnectTimeoutException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BotUiClientTest {
    @Test
    fun `timeouts and lost connections have their own status`() {
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, statusOf(HttpConnectTimeoutException("")))
        assertEquals(HttpStatus.BAD_GATEWAY, statusOf(IOException()))
    }

    private fun statusOf(error: IOException) =
        assertFailsWith<ResponseStatusException> { translateBotErrors { throw error } }.statusCode
}
