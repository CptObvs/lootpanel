package io.github.cptobvs.lootpanel.proxy

import org.springframework.http.HttpHeaders
import org.springframework.web.socket.BinaryMessage
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.SubProtocolCapable
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.handler.AbstractWebSocketHandler
import java.net.URI
import java.util.concurrent.LinkedBlockingQueue

/** Greets like a VNC server and echoes all messages. */
class BotWebSocket :
    AbstractWebSocketHandler(),
    SubProtocolCapable {
    class Handshake(val uri: URI, val headers: HttpHeaders)

    val handshakes = LinkedBlockingQueue<Handshake>()
    val closes = LinkedBlockingQueue<CloseStatus>()

    override fun getSubProtocols() = listOf(SUBPROTOCOL)

    override fun afterConnectionEstablished(session: WebSocketSession) {
        session.binaryMessageSizeLimit = MAX_MESSAGE_BYTES
        session.textMessageSizeLimit = MAX_MESSAGE_BYTES
        handshakes.add(Handshake(session.uri!!, session.handshakeHeaders))
        session.sendMessage(BinaryMessage(GREETING.toByteArray()))
    }

    override fun handleTextMessage(session: WebSocketSession, message: TextMessage) = when (message.payload) {
        CLOSE_COMMAND -> session.close(CLOSED_BY_BOT)
        else -> session.sendMessage(message)
    }

    override fun handleBinaryMessage(session: WebSocketSession, message: BinaryMessage) = session.sendMessage(message)

    override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) {
        closes.add(status)
    }

    companion object {
        const val PATH = "/fake-bot/vnc"
        const val SUBPROTOCOL = "binary"
        const val GREETING = "RFB 003.008\n"
        const val CLOSE_COMMAND = "close"
        val CLOSED_BY_BOT = CloseStatus(4001, "bot is done")
        private const val MAX_MESSAGE_BYTES = 8 * 1024 * 1024
    }
}
