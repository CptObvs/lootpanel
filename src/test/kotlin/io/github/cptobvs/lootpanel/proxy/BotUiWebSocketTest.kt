package io.github.cptobvs.lootpanel.proxy

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.web.socket.CloseStatus
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.net.URI
import java.net.http.WebSocket
import java.net.http.WebSocketHandshakeException
import java.nio.ByteBuffer
import java.util.concurrent.BlockingQueue
import java.util.concurrent.CompletionStage
import java.util.concurrent.ExecutionException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BotUiWebSocketTest : BotUiIntegrationTest() {
    @Autowired
    private lateinit var bot: BotWebSocket

    private val listener = CollectingListener()

    @BeforeEach
    fun registerBot() {
        botPorts["one"] = panelPort
        bot.handshakes.clear()
        bot.closes.clear()
    }

    @Test
    fun `handshake keeps query and subprotocol but no credentials`() {
        val socket = connect(subprotocols = listOf("other", BotWebSocket.SUBPROTOCOL))
        assertEquals(BotWebSocket.SUBPROTOCOL, socket.subprotocol)
        with(bot.handshakes.next()) {
            assertEquals("value=a%26b&value=c", uri.rawQuery)
            assertEquals("http://127.0.0.1:$panelPort", headers.origin)
            assertEquals(listOf("tdm_session=mine"), headers["Cookie"])
            assertNull(headers["Authorization"])
        }
    }

    @Test
    fun `subprotocol is optional`() {
        assertEquals("", connect().subprotocol)
    }

    @Test
    fun `text and binary messages of any size are relayed`() {
        val socket = connect()
        assertEquals(BotWebSocket.GREETING, listener.binaries.next().decodeToString())

        val image = Random(1).nextBytes(5_000_000)
        socket.sendBinary(ByteBuffer.wrap(image), true).get()
        assertContentEquals(image, listener.binaries.next())

        val text = "Grüße 🎮".repeat(100_000)
        socket.sendText(text, true).get()
        assertEquals(text, listener.texts.next())

        socket.sendText("one ", false).get()
        socket.sendText("message", true).get()
        assertEquals("one message", listener.texts.next())
    }

    @Test
    fun `close of the browser reaches the bot`() {
        connect().sendClose(3000, "tab closed").get()
        assertEquals(CloseStatus(3000, "tab closed"), bot.closes.next())
    }

    @Test
    fun `lost browser closes the connection to the bot`() {
        val socket = connect()
        bot.handshakes.next()
        socket.abort()
        assertNotNull(bot.closes.next())
    }

    @Test
    fun `close of the bot reaches the browser`() {
        connect().sendText(BotWebSocket.CLOSE_COMMAND, true).get()
        assertEquals(BotWebSocket.CLOSED_BY_BOT, listener.closes.next())
    }

    @Test
    fun `open connection ends when the user loses access`() {
        val socket = connect()
        bot.handshakes.next()
        socket.sendText("still there", true).get()
        assertEquals("still there", listener.texts.next())
        botPorts.clear()
        assertEquals(CloseStatus.POLICY_VIOLATION.code, listener.closes.next().code)
        assertNotNull(bot.closes.next())
    }

    @Test
    fun `handshake is refused without access`() {
        assertEquals(401, refusedStatus { connect(cookie = "tdm_session=mine") })
        assertEquals(
            401,
            refusedStatus {
                connect(cookie = "${BotUiAccess.COOKIE_NAME}=${FakeTokenService.uiToken("two")}")
            },
        )
        assertEquals(403, refusedStatus { connect(origin = FOREIGN_ORIGIN) })
        botPorts.clear()
        assertEquals(404, refusedStatus { connect() })
        assertTrue(bot.handshakes.isEmpty())
    }

    @Test
    fun `stopped bot is a bad gateway`() {
        botPorts["one"] = ServerSocket(0).use { it.localPort }
        assertEquals(502, refusedStatus { connect() })
    }

    private fun connect(
        cookie: String = "$UI_COOKIE; other=private; tdm_session=mine",
        origin: String = "http://$panelHost",
        subprotocols: List<String> = emptyList(),
    ): WebSocket {
        // The proxy adds the bot's path to the root of its port, where the panel has its context path.
        val uri = URI("ws://$panelHost$UI/api${BotWebSocket.PATH}?value=a%26b&value=c")
        val builder = browser.newWebSocketBuilder()
            .header("Cookie", cookie).header("Origin", origin).header("Authorization", "Bearer secret")
            .header("X-Forwarded-Proto", "http") // as sent by Caddy
        if (subprotocols.isNotEmpty()) builder.subprotocols(subprotocols.first(), *subprotocols.drop(1).toTypedArray())
        return builder.buildAsync(uri, listener).get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    private fun refusedStatus(connect: () -> Unit): Int {
        val cause = assertFailsWith<ExecutionException> { connect() }.cause as WebSocketHandshakeException
        return cause.response.statusCode()
    }

    private class CollectingListener : WebSocket.Listener {
        val texts = LinkedBlockingQueue<String>()
        val binaries = LinkedBlockingQueue<ByteArray>()
        val closes = LinkedBlockingQueue<CloseStatus>()
        private val text = StringBuilder()
        private val binary = ByteArrayOutputStream()

        override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
            text.append(data)
            if (last) texts.add(text.toString().also { text.clear() })
            webSocket.request(1)
            return null
        }

        override fun onBinary(webSocket: WebSocket, data: ByteBuffer, last: Boolean): CompletionStage<*>? {
            binary.write(ByteArray(data.remaining()).also(data::get))
            if (last) binaries.add(binary.toByteArray().also { binary.reset() })
            webSocket.request(1)
            return null
        }

        override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
            closes.add(CloseStatus(statusCode, reason))
            return null
        }
    }

    private companion object {
        const val TIMEOUT_SECONDS = 10L

        fun <T : Any> BlockingQueue<T>.next(): T = assertNotNull(poll(TIMEOUT_SECONDS, TimeUnit.SECONDS))
    }
}
