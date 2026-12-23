package io.github.cptobvs.lootpanel.kick

import com.sun.net.httpserver.HttpServer
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceMonitor
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.user.User
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertTimeoutPreemptively
import org.springframework.beans.factory.annotation.Autowired
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KickTest : IntegrationTest() {
    @Autowired private lateinit var monitor: InstanceMonitor

    private lateinit var user: User
    private lateinit var bot: Instance
    private lateinit var api: HttpServer
    private var status = "missing_credentials"
    private var reason = "credentials_missing"
    private var pending = "null"

    @BeforeEach
    fun startBot() {
        user = createUser("alice")
        post("/instances", user, """{"miner_type": "KickDropsMiner"}""").andExpect { status { isCreated() } }
        bot = instances.findByUserIdOrderByCreatedAt(user.id).single()
        post("/instances/${bot.id}/start", user)
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }
        bot = reload(bot)
        val key = docker.specs.getValue(bot.containerName).environment.getValue("LURKLOOT_SERVE_TOKEN")
        api = HttpServer.create(InetSocketAddress(InetAddress.ofLiteral("127.0.0.1"), bot.port!!), 0).apply {
            createContext("/v1/session/auth") { exchange ->
                exchange.use {
                    val isAllowed = it.requestHeaders.getFirst("Authorization") == "Bearer $key"
                    if (it.requestMethod == "POST") pending = login("https://kick.com/tv/login?uuid=A&code=123456")
                    val answer = if (it.requestMethod == "POST") {
                        """{"deviceLogin": $pending}"""
                    } else {
                        """{"platforms": {"kick": {"auth": {"status": "$status", "reasonCode": "$reason"}, "deviceLogin": $pending}}}"""
                    }.toByteArray()
                    it.sendResponseHeaders(if (isAllowed) 200 else 401, answer.size.toLong())
                    it.responseBody.write(answer)
                }
            }
            start()
        }
    }

    @AfterEach
    fun stopApi() = api.stop(0)

    private fun login(url: String) =
        """{"status": "pending", "verificationUrl": "$url", "userCode": "123456",
            "expiresAt": "2026-01-01T10:00:00.000Z"}"""

    private fun state(content: String) =
        properties.instancesDir.resolve(bot.id).resolve("data").createDirectories().resolve("state.json")
            .writeText(content)

    @Test
    fun `guides through the login`() {
        monitor.check()
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.kick_login.signed_in") { value(false) }
            jsonPath("$.kick_login.url") { value(null) }
            jsonPath("$.has_web_ui") { value(false) }
        }
        post("/instances/${bot.id}/kick/login", user).andExpect {
            status { isOk() }
            jsonPath("$.kick_login.code") { value("123456") }
            jsonPath("$.kick_login.url") { value("https://kick.com/tv/login?uuid=A&code=123456") }
        }
        status = "healthy"
        pending = "null"
        monitor.check()
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.kick_login.signed_in") { value(true) } }

        post("/instances/${bot.id}/ui-session", user).andExpect { status { isConflict() } }
        post("/instances/${bot.id}/kick/login", createUser("eve")).andExpect { status { isNotFound() } }
    }

    @Test
    fun `does not wait for a bot that never finishes its answer`() {
        api.removeContext("/v1/session/auth")
        api.createContext("/v1/session/auth") {
            it.sendResponseHeaders(200, 1000)
            it.responseBody.flush()
        }
        assertTimeoutPreemptively(Duration.ofSeconds(15)) { monitor.check() }
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.kick_login") { value(null) } }
    }

    @Test
    fun `logs in with a token until the user prefers the phone`() {
        val token = "1234567%7CabcdefGHIJKLmnop"

        fun environment() = docker.specs.getValue(bot.containerName).environment["SA_KICK_SESSION_TOKEN"]

        fun awaitRestart(expected: String?) = eventually {
            assertEquals(expected, environment())
            assertEquals(InstanceStatus.RUNNING, reload(bot).status)
        }
        for (invalid in listOf("short", "1234567 abcdefGHIJKLmnop", "1234567%7abcdefGHIJKLm%")) {
            put("/instances/${bot.id}/kick/token", user, """{"token": "$invalid"}""").andExpect {
                status { isBadRequest() }
                jsonPath("$.detail") { value("token: is not a session token of Kick") }
            }
        }
        put("/instances/${bot.id}/kick/token", createUser("eve"), """{"token": "$token"}""")
            .andExpect { status { isNotFound() } }
        put("/instances/${bot.id}/kick/token", user, """{"token": "$token"}""").andExpect { status { isOk() } }
        awaitRestart(token)

        status = "unavailable"
        reason = "network_unavailable"
        monitor.check()
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.kick_login") { value(null) } }
        reason = "platform_unavailable"
        monitor.check()
        val answer = get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.kick_login.token_failed") { value(true) }
        }.andReturn().response.contentAsString
        assertFalse(token in answer)

        post("/instances/${bot.id}/kick/login", user).andExpect { status { isOk() } }
        awaitRestart(null)
    }

    @Test
    fun `does not trust links to other sites`() {
        pending = login("https://kick.com.example.org/")
        monitor.check()
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.kick_login") { value(null) } }
    }

    @Test
    fun `collects drops of the chosen games`() {
        val config = properties.instancesDir.resolve(bot.id).resolve("config.json")
        assertContains(config.readText(), """"categoryMode":"all"""")

        patch("/instances/${bot.id}", user, """{"games": [" Rust ", "rust", "Say \"hi\""]}""").andExpect {
            jsonPath("$.games.length()") { value(2) }
            jsonPath("$.restart_required") { value(true) }
        }
        patch("/instances/${bot.id}", user, """{"games": [" "]}""").andExpect { status { isBadRequest() } }
        val started = reload(bot).lastStartedAt!!
        post("/instances/${bot.id}/restart", user)
        eventually {
            assertEquals(InstanceStatus.RUNNING, reload(bot).status)
            assertTrue(reload(bot).lastStartedAt!! > started)
        }
        assertContains(config.readText(), """"categories":[{"id":"Rust","name":"Rust"},{"id":"Say \"hi\"""")
    }

    @Test
    fun `lists games with drops and claimed drops`() {
        state(
            """{"campaigns": {"kick": [
                {"name": "Gifts from Santa", "gameName": "Rust", "status": "active", "rewards": [{"name": "Hat"}]},
                {"name": "Old", "gameName": "Chess", "status": "expired", "rewards": []}]}}""",
        )
        get("/instances/${bot.id}/kick/games", user).andExpect {
            jsonPath("$.length()") { value(1) }
            jsonPath("$[0]") { value("Rust") }
        }
        docker.output[bot.containerName] = listOf(
            "2026-01-01T10:00:00.123Z INFO [kick] Started farming Hat from Gifts from Santa",
            "2026-01-01T11:00:00.123Z INFO [kick] Claimed Hat from Gifts from Santa automatically",
            "2026-01-02T11:00:00.123Z INFO [kick] Claimed Skin from Unknown manually",
        )
        repeat(2) { monitor.check() }
        docker.output.clear()
        get("/instances/${bot.id}/drops", user).andExpect {
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].campaign") { value("Unknown") }
            jsonPath("$[1].reward") { value("Hat") }
            jsonPath("$[1].campaign") { value("Gifts from Santa") }
            jsonPath("$[1].game") { value("Rust") }
            jsonPath("$[1].claimed_at") { value("2026-01-01T11:00:00.123Z") }
        }
    }
}
