package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.ProblemWriter
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.server.ServerHttpRequest
import org.springframework.http.server.ServerHttpResponse
import org.springframework.http.server.ServletServerHttpRequest
import org.springframework.http.server.ServletServerHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.socket.WebSocketHandler
import org.springframework.web.socket.WebSocketHttpHeaders
import org.springframework.web.socket.server.HandshakeHandler
import org.springframework.web.socket.server.support.DefaultHandshakeHandler
import org.springframework.web.util.ServletRequestPathUtils
import org.springframework.web.util.pattern.PathPatternParser

/** Connects to the bot before it accepts the browser's WebSocket, as the bot chooses the subprotocol. */
@Component
class BotUiHandshakeHandler(
    private val access: BotUiAccess,
    private val client: BotUiClient,
    private val problems: ProblemWriter,
    private val properties: BotUiProperties,
) : HandshakeHandler {
    private val browserHandshake = DefaultHandshakeHandler()

    override fun doHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WebSocketHandler,
        attributes: Map<String, Any>,
    ): Boolean {
        val relay = try {
            connect((request as ServletServerHttpRequest).servletRequest)
        } catch (e: ResponseStatusException) {
            val status = HttpStatus.valueOf(e.statusCode.value())
            problems.write((response as ServletServerHttpResponse).servletResponse, status, e.reason.orEmpty())
            return false
        }
        var isAccepted = false
        try {
            isAccepted = browserHandshake.doHandshake(request, response, relay, attributes)
        } finally {
            if (!isAccepted) relay.abort()
        }
        return isAccepted
    }

    private fun connect(request: HttpServletRequest): WebSocketRelay {
        val target = access.authorize(instanceId(request), request)
        val subprotocols = request.getHeaders(WebSocketHttpHeaders.SEC_WEBSOCKET_PROTOCOL).asSequence()
            .flatMap { it.split(",") }.map(String::trim).filter(String::isNotEmpty).distinct().toList()
        val relay = WebSocketRelay(properties.checkInterval, access.permission(instanceId(request), request))
        relay.bot = client.openWebSocket(target.webSocketUri, headersForBot(request, target), subprotocols, relay)
        return relay
    }

    /** Handler mappings, unlike controllers, do not provide the path variables. */
    private fun instanceId(request: HttpServletRequest): String {
        val path = ServletRequestPathUtils.getParsedRequestPath(request).pathWithinApplication()
        return checkNotNull(PATH_PATTERN.matchAndExtract(path)?.uriVariables[INSTANCE_ID])
    }

    companion object {
        private const val INSTANCE_ID = "instanceId"
        const val PATH = "/instances/{$INSTANCE_ID}/ui/**"
        private val PATH_PATTERN = PathPatternParser.defaultInstance.parse(PATH)
    }
}
