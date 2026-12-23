package io.github.cptobvs.lootpanel.proxy

import org.springframework.web.socket.BinaryMessage
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.PingMessage
import org.springframework.web.socket.SubProtocolCapable
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketMessage
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.handler.AbstractWebSocketHandler
import java.io.IOException
import java.net.http.WebSocket
import java.nio.ByteBuffer
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.TimeUnit

/**
 * Passes messages between a browser and a bot, in parts of any size. The next part is only read when the other side
 * has taken the last one, so a slow side slows the other one down instead of filling the memory.
 *
 * @param isAllowed asked again and again while the connection is open, as it may stay open for hours
 */
class WebSocketRelay(private val checkInterval: Duration, private val isAllowed: () -> Boolean) :
    AbstractWebSocketHandler(),
    WebSocket.Listener,
    SubProtocolCapable {
    lateinit var bot: WebSocket

    @Volatile
    private var browser: WebSocketSession? = null

    override fun supportsPartialMessages() = true

    override fun getSubProtocols() = listOf(bot.subprotocol).filter(String::isNotEmpty)

    fun abort() = bot.abort()

    override fun afterConnectionEstablished(session: WebSocketSession) {
        browser = session
        if (bot.isInputClosed) session.close(CloseStatus.SERVER_ERROR) else bot.request(1)
        Thread.startVirtualThread { keepAlive(session) }
    }

    /** Web servers in front of the panel cut idle connections, and VNC is silent while nothing moves on the screen. */
    private fun keepAlive(session: WebSocketSession) {
        while (session.isOpen) {
            Thread.sleep(checkInterval)
            try {
                if (!isAllowed()) return refuse(session)
                session.sendMessage(PingMessage())
            } catch (_: IOException) {
                // The browser is gone, which ends the connection anyway.
            } catch (_: IllegalStateException) {
                // Closed or in use at this moment
            }
        }
    }

    /** The bot comes first, because the browser may not react to the close. */
    private fun refuse(session: WebSocketSession) {
        bot.abort()
        session.close(CloseStatus.POLICY_VIOLATION)
    }

    override fun handleTextMessage(session: WebSocketSession, message: TextMessage) =
        await(bot.sendText(message.payload, message.isLast))

    override fun handleBinaryMessage(session: WebSocketSession, message: BinaryMessage) =
        await(bot.sendBinary(message.payload, message.isLast))

    override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) {
        val relayed = relayable(status)
        bot.sendClose(relayed.code, relayed.reason.orEmpty())
        // In case the bot does not answer
        CompletableFuture.delayedExecutor(CLOSE_TIMEOUT_SECONDS, TimeUnit.SECONDS).execute(bot::abort)
    }

    /** The first message is requested when the browser is connected. */
    override fun onOpen(webSocket: WebSocket) = Unit

    override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean) =
        sendToBrowser(webSocket, TextMessage(data, last))

    override fun onBinary(webSocket: WebSocket, data: ByteBuffer, last: Boolean) =
        sendToBrowser(webSocket, BinaryMessage(data, last))

    override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
        browser?.close(relayable(CloseStatus(statusCode, reason)))
        return null
    }

    override fun onError(webSocket: WebSocket, error: Throwable) {
        webSocket.abort()
        browser?.close(CloseStatus.SERVER_ERROR)
    }

    /** Blocks until the browser has taken the message. */
    private fun sendToBrowser(webSocket: WebSocket, message: WebSocketMessage<*>): CompletionStage<*>? {
        browser?.sendMessage(message)
        webSocket.request(1)
        return null
    }

    private fun await(sending: CompletableFuture<WebSocket>) {
        sending.get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    /** Some codes only describe what happened locally or are reserved for one side. */
    private fun relayable(status: CloseStatus) = when (status.code) {
        in RELAYED_CODES, in APPLICATION_CODES -> status
        CloseStatus.NO_STATUS_CODE.code -> CloseStatus.NORMAL
        else -> CloseStatus.SERVER_ERROR
    }

    private companion object {
        const val SEND_TIMEOUT_SECONDS = 30L
        const val CLOSE_TIMEOUT_SECONDS = 5L
        val RELAYED_CODES =
            setOf(CloseStatus.NORMAL, CloseStatus.GOING_AWAY, CloseStatus.POLICY_VIOLATION, CloseStatus.SERVER_ERROR)
                .map(CloseStatus::getCode)

        /** Free for use by applications and libraries */
        val APPLICATION_CODES = 3000..4999
    }
}
