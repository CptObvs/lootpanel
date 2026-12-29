package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.security.TokenService
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserActivity
import io.github.cptobvs.lootpanel.user.UserRole
import org.mockito.Mockito.mock
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.core.annotation.Order
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.web.SecurityFilterChain
import org.springframework.web.socket.server.support.WebSocketHandlerMapping
import org.springframework.web.socket.server.support.WebSocketHttpRequestHandler
import java.util.concurrent.ConcurrentHashMap

/** The proxy without database and bots. The panel's own port also serves a WebSocket that plays the bot. */
@TestConfiguration(proxyBeanMethods = false)
@EnableConfigurationProperties(BotUiProperties::class)
@EnableAutoConfiguration(
    exclude = [
        DataSourceAutoConfiguration::class, HibernateJpaAutoConfiguration::class,
        DataJpaRepositoriesAutoConfiguration::class, FlywayAutoConfiguration::class,
    ],
)
class BotUiTestConfig {
    @Bean
    fun botPorts() = BotPorts()

    @Bean
    fun tokenService(): TokenService = FakeTokenService()

    @Bean
    fun userActivity(): UserActivity = mock(UserActivity::class.java)

    @Bean
    fun botWebSocket() = BotWebSocket()

    @Bean
    fun botWebSocketMapping(bot: BotWebSocket) = WebSocketHandlerMapping().apply {
        order = -1
        setUrlMap(mapOf(BotWebSocket.PATH to WebSocketHttpRequestHandler(bot)))
    }

    @Bean
    @Order(0)
    fun botWebSocketSecurity(http: HttpSecurity): SecurityFilterChain {
        http {
            securityMatcher(BotWebSocket.PATH)
            authorizeHttpRequests { authorize(anyRequest, permitAll) }
        }
        return http.build()
    }
}

/** Ports of the running bots by instance id. */
class BotPorts : BotUiLocator {
    private val ports = ConcurrentHashMap<String, Int>()

    operator fun set(instanceId: String, port: Int) {
        ports[instanceId] = port
    }

    fun clear() = ports.clear()

    override fun requirePort(instanceId: String, user: CurrentUser) =
        ports[instanceId] ?: throw NotFoundException("Instance not found")

    override fun queryOf(instanceId: String, user: CurrentUser) = "?scale=true"
}

class FakeTokenService : TokenService {
    override fun createAccessToken(user: User) = ACCESS_TOKEN

    override fun createUiTicket(userId: String, instanceId: String) = uiTicket(instanceId)

    override fun createUiToken(userId: String, instanceId: String) = uiToken(instanceId)

    override fun verifyAccessToken(token: String) = USER.takeIf { token == ACCESS_TOKEN }

    override fun verifyUiToken(token: String, instanceId: String) = USER.takeIf { token == uiToken(instanceId) }

    override fun verifyUiTicket(ticket: String, instanceId: String) = USER.takeIf { ticket == uiTicket(instanceId) }

    companion object {
        const val ACCESS_TOKEN = "access-token"
        private val USER = CurrentUser("user-id", UserRole.USER)

        fun uiTicket(instanceId: String) = "ui-ticket-of-$instanceId"

        fun uiToken(instanceId: String) = "ui-token-of-$instanceId"
    }
}
