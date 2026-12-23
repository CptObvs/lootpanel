package io.github.cptobvs.lootpanel.proxy

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.socket.handler.AbstractWebSocketHandler
import org.springframework.web.socket.server.support.OriginHandshakeInterceptor
import org.springframework.web.socket.server.support.WebSocketHandlerMapping
import org.springframework.web.socket.server.support.WebSocketHttpRequestHandler

@Configuration
class BotUiWebSocketConfig {
    /** Shares its URLs with the [BotUiController], but only takes the WebSocket upgrades. */
    @Bean
    fun botUiWebSocketMapping(handshakeHandler: BotUiHandshakeHandler) = WebSocketHandlerMapping().apply {
        order = BEFORE_CONTROLLERS
        setWebSocketUpgradeMatch(true)
        // The handshake replaces the empty handler with one per connection.
        val requestHandler = WebSocketHttpRequestHandler(object : AbstractWebSocketHandler() {}, handshakeHandler)
        // BotUiAccess compares the origin. Spring's own check fails behind a web server with an unusual port.
        requestHandler.setHandshakeInterceptors(listOf(OriginHandshakeInterceptor(listOf(CorsConfiguration.ALL))))
        setUrlMap(mapOf(BotUiHandshakeHandler.PATH to requestHandler))
    }

    private companion object {
        const val BEFORE_CONTROLLERS = -1
    }
}
