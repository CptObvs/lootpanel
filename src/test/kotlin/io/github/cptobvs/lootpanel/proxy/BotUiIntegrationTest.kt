package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.ApiExceptionHandler
import io.github.cptobvs.lootpanel.common.ProblemWriter
import io.github.cptobvs.lootpanel.security.SecurityConfig
import org.junit.jupiter.api.AfterEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import java.net.http.HttpClient

/** Runs the proxy on a real port, where `one` and `two` are instances. */
@SpringBootTest(
    classes = [
        BotUiTestConfig::class, SecurityConfig::class, ProblemWriter::class, ApiExceptionHandler::class,
        BotUiController::class, BotUiServiceImpl::class, BotUiAccess::class, BotUiClient::class,
        BotUiWebSocketConfig::class, BotUiHandshakeHandler::class,
    ],
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
)
abstract class BotUiIntegrationTest {
    @LocalServerPort
    protected var panelPort = 0

    @Autowired
    protected lateinit var botPorts: BotPorts

    protected val browser: HttpClient = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build()
    protected val panelHost get() = "localhost:$panelPort"

    @AfterEach
    fun removeBots() {
        browser.shutdownNow()
        botPorts.clear()
    }

    protected companion object {
        const val UI = "/api/instances/one/ui"
        val UI_COOKIE = "${BotUiAccess.COOKIE_NAME}=${FakeTokenService.uiToken("one")}"
        const val FOREIGN_ORIGIN = "https://attacker.test"
    }
}
