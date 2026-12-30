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
import java.time.Instant
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KickTest : IntegrationTest() {
    @Autowired private lateinit var monitor: InstanceMonitor

    @Autowired private lateinit var schedule: KickSchedule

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

        patch(
            "/instances/${bot.id}",
            user,
            """{"skip_games": true, "drops_order": "lowest_availability", "kick_settings":
                {"unlinked_campaigns": "last", "skip_subscriptions": true, "claim_challenges": false}}""",
        ).andExpect {
            jsonPath("$.skip_games") { value(true) }
            jsonPath("$.restart_required") { value(true) }
        }
        val restarted = reload(bot).lastStartedAt!!
        post("/instances/${bot.id}/restart", user)
        eventually {
            assertEquals(InstanceStatus.RUNNING, reload(bot).status)
            assertTrue(reload(bot).lastStartedAt!! > restarted)
        }
        val all = config.readText()
        assertContains(all, """"categoryMode":"all"""")
        assertContains(all, """"blockedCategories":[{"id":"Rust"""")
        assertContains(all, """"priorityMode":"lowest_availability"""")
        assertContains(
            all,
            """"unlinkedCampaigns":"last","rewardFilter":{"subscriptions":"skip"},"autoClaimChallenges":false""",
        )
    }

    @Test
    fun `does not run for drops of a skipped game`() {
        patch("/instances/${bot.id}", user, """{"games": ["rust"], "skip_games": true}""")
        settle()
        schedule.apply(listOf(campaign("Chess", "a")))
        assertStaysRunning()
        schedule.apply(listOf(campaign("Rust", "hat")))
        awaitPause()
    }

    private fun campaign(game: String, reward: String, end: Duration = Duration.ofDays(1)) = PublicCampaign(
        PublicCampaign.Named(game),
        Instant.now() - Duration.ofDays(2),
        Instant.now() + end,
        listOf(PublicCampaign.Reward(reward)),
    )

    private fun assertStaysRunning() = assertEquals(InstanceStatus.RUNNING, reload(bot).status)

    /** Signed in and running long enough for the schedule to stop it. */
    private fun settle() {
        status = "healthy"
        jdbc.sql("UPDATE miner_instances SET last_started_at = now() - interval '1 hour'").update()
        monitor.check()
    }

    /** It already waits for drops while it is still being stopped. */
    private fun awaitPause() = eventually {
        assertEquals(InstanceStatus.STOPPED, reload(bot).status)
        assertTrue(reload(bot).waitsForDrops)
    }

    private fun pause() {
        settle()
        schedule.apply(emptyList())
        awaitPause()
    }

    @Test
    fun `only runs while there are drops for it`() {
        patch("/instances/${bot.id}", user, """{"games": ["rust"]}""")
        schedule.apply(emptyList())
        assertStaysRunning() // It is not logged in yet.
        settle()
        schedule.apply(listOf(campaign("Rust", "hat")))
        assertStaysRunning()

        state("""{"campaigns": {"kick": [{"name": "A", "status": "completed", "rewards": [{"id": "hat"}]}]}}""")
        schedule.apply(listOf(campaign("Rust", "new")))
        assertStaysRunning()
        val expiresAt = reload(bot).expiresAt
        schedule.apply(
            listOf(
                campaign("Rust", "hat"),
                campaign("Chess", "a"),
                campaign("Rust", "b", Duration.ofDays(1).negated()),
            ),
        )
        awaitPause()
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.status") { value("stopped") }
            jsonPath("$.waits_for_drops") { value(true) }
        }

        schedule.apply(listOf(campaign("Chess", "a")))
        assertEquals(InstanceStatus.STOPPED, reload(bot).status)
        docker.pullError = "no connection"
        docker.images.clear()
        schedule.apply(listOf(campaign("Rust", "new")))
        eventually { assertContains(reload(bot).lastError.orEmpty(), "Could not start") }
        // From now on like every bot that fails: a limited number of attempts, then a message.
        assertFalse(reload(bot).waitsForDrops)
        assertTrue(reload(bot).retryAt!! > Instant.now())
        docker.pullError = null
        jdbc.sql("UPDATE miner_instances SET retry_at = now() - interval '1 minute'").update()
        monitor.check()
        eventually { assertStaysRunning() }
        assertFalse(reload(bot).waitsForDrops)
        assertEquals(expiresAt, reload(bot).expiresAt)
    }

    @Test
    fun `does not start again once its owner stops it or its time is over`() {
        pause()
        docker.stopError = "no connection" // Docker is not needed for a bot that has already stopped.
        post("/instances/${bot.id}/stop", user).andExpect { status { isAccepted() } }
        assertEquals(InstanceStatus.STOPPED, reload(bot).status)
        assertFalse(reload(bot).waitsForDrops)
        post("/instances/${bot.id}/stop", user).andExpect { status { isConflict() } }
        schedule.apply(listOf(campaign("Rust", "hat")))
        assertEquals(InstanceStatus.STOPPED, reload(bot).status)

        jdbc.sql("UPDATE miner_instances SET waits_for_drops = true, expires_at = now() - interval '1 minute'").update()
        schedule.apply(listOf(campaign("Rust", "hat")))
        eventually {
            assertFalse(reload(bot).waitsForDrops)
            // Tells the web app that the time was over, not that the owner has stopped it.
            assertTrue(reload(bot).lastStoppedAt!! > reload(bot).expiresAt)
            assertEquals(InstanceStatus.STOPPED, reload(bot).status)
        }
    }

    @Test
    fun `keeps waiting when the server is restarted during the stop`() {
        settle()
        docker.stopError = "no connection"
        schedule.apply(emptyList())
        eventually { assertContains(reload(bot).lastError.orEmpty(), "Could not stop") }
        assertStaysRunning()
        assertFalse(reload(bot).waitsForDrops)

        docker.stopError = null
        pause()
        jdbc.sql("UPDATE miner_instances SET status = 'STOPPING'").update()
        // The task that has stopped it may not be over yet. Until then the monitor leaves the bot alone.
        eventually {
            monitor.check()
            assertEquals(InstanceStatus.STOPPED, reload(bot).status)
        }
        assertTrue(reload(bot).waitsForDrops)
        assertEquals(null, reload(bot).lastError)
    }

    @Test
    fun `runs all the time if its owner wants that`() {
        pause()
        patch("/instances/${bot.id}", user, """{"drops_only": false}""").andExpect {
            jsonPath("$.drops_only") { value(false) }
        }
        schedule.apply(emptyList())
        eventually { assertStaysRunning() }
        settle()
        schedule.apply(emptyList())
        assertStaysRunning()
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
