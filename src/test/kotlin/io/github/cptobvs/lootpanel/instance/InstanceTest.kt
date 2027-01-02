package io.github.cptobvs.lootpanel.instance

import com.jayway.jsonpath.JsonPath
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.bot.TwitchPointsBot
import io.github.cptobvs.lootpanel.check.BotsCheck
import io.github.cptobvs.lootpanel.check.CheckLevel
import io.github.cptobvs.lootpanel.docker.ContainerPhase
import io.github.cptobvs.lootpanel.docker.ContainerState
import io.github.cptobvs.lootpanel.docker.LocalImage
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.results.ClaimedDropRepository
import io.github.cptobvs.lootpanel.results.CodeReminder
import io.github.cptobvs.lootpanel.results.DropRecorder
import io.github.cptobvs.lootpanel.results.DropsReader
import io.github.cptobvs.lootpanel.settings.SettingsService
import io.github.cptobvs.lootpanel.store.StoreAccount
import io.github.cptobvs.lootpanel.store.StoreRepository
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.test.web.servlet.get
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.CountDownLatch
import kotlin.io.path.createDirectories
import kotlin.io.path.createSymbolicLinkPointingTo
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InstanceTest : IntegrationTest() {
    @Autowired private lateinit var accounts: StoreRepository

    @Autowired private lateinit var settings: SettingsService

    @Autowired private lateinit var monitor: InstanceMonitor

    @Autowired private lateinit var missingStreamers: MissingStreamers

    @Autowired private lateinit var codeReminder: CodeReminder

    @Autowired private lateinit var pointsBot: TwitchPointsBot

    @Autowired private lateinit var strayContainers: StrayContainers

    @Autowired private lateinit var updates: InstanceUpdates

    @Autowired private lateinit var lifecycle: InstanceLifecycle

    @Autowired private lateinit var botsCheck: BotsCheck

    @Autowired private lateinit var dropsReader: DropsReader

    @Autowired private lateinit var claimedDrops: ClaimedDropRepository

    @Autowired private lateinit var recorder: DropRecorder

    private lateinit var user: User

    @BeforeEach
    fun createOwner() {
        user = createUser("alice")
    }

    private fun createBot(body: String): Instance {
        post("/instances", user, body).andExpect { status { isCreated() } }
        return instances.findByUserIdOrderByCreatedAt(user.id).last()
    }

    private fun createDropsBot() = createBot("""{"miner_type": "TwitchDropsMiner"}""")

    private fun createPointsBot() =
        createBot(
            """{"miner_type": "TwitchPointsMiner", "twitch_username": "me", "streamers": ["One", "two", "two"]}""",
        )

    private fun pointsSettings(betPercent: Int) =
        """{"priority": "fewest_points", "subscribed_first": true, "claim_drops": true,
            "follow_raids": false, "join_chat": false,
            "predictions": true, "bet_strategy": "high_odds", "bet_percent": $betPercent,
            "bet_max_points": 1000, "bet_min_balance": 0, "bet_max_users": null, "community_goals": true}"""

    private fun dataFile(bot: Instance, name: String) =
        properties.instancesDir.resolve(bot.id).resolve("data").createDirectories().resolve(name)

    private fun createGamesBot() = createBot("""{"miner_type": "GamesClaimer", "stores": ["gog", "gog", "prime"]}""")

    private fun start(bot: Instance): Instance {
        post("/instances/${bot.id}/start", user).andExpect {
            status { isAccepted() }
            jsonPath("$.status") { value("starting") }
        }
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }
        return reload(bot)
    }

    private fun enableDiscord() {
        call(HttpMethod.PUT, "/account/discord-webhook", user, """{"url": "https://discord.com/api/webhooks/1/abc"}""")
            .andExpect { status { isNoContent() } }
    }

    @Test
    fun `starts, restarts and stops a bot`() {
        val bot = start(createDropsBot())
        val spec = assertNotNull(docker.specs[bot.containerName])
        assertEquals(8080, spec.publishedPort?.containerPort)
        assertEquals(bot.port, spec.publishedPort?.hostPort)
        assertEquals(listOf(properties.bots.images.twitchDrops), docker.pulled)
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.has_web_ui") { value(true) } }
        post("/instances/${bot.id}/start", user).andExpect { status { isConflict() } }

        post("/instances/${bot.id}/restart", user).andExpect { status { isAccepted() } }
        eventually {
            val restarted = reload(bot)
            assertEquals(InstanceStatus.RUNNING, restarted.status)
            assertTrue(restarted.lastStartedAt!! > bot.lastStartedAt)
        }

        post("/instances/${bot.id}/stop", user).andExpect { status { isAccepted() } }
        eventually { assertEquals(InstanceStatus.STOPPED, reload(bot).status) }
        assertNull(reload(bot).port)
        assertNull(reload(bot).lastError)
    }

    @Test
    fun `bots get different ports`() {
        val first = start(createDropsBot())
        val second = start(createDropsBot())
        assertTrue(first.port != second.port)
    }

    @Test
    fun `reports why a bot does not start`() {
        docker.pullError = "no route to registry"
        val bot = createDropsBot()
        post("/instances/${bot.id}/start", user)
        eventually { assertEquals("Could not start: no route to registry", reload(bot).lastError) }
        assertEquals(InstanceStatus.STOPPED, reload(bot).status)

        // An existing image is used when the update fails.
        docker.images[properties.bots.images.twitchDrops] = LocalImage("old", Instant.EPOCH, null)
        assertNull(start(bot).lastError)
    }

    @Test
    fun `a bot that cannot be stopped stays running`() {
        val bot = start(createDropsBot())
        docker.stopError = "daemon is down"
        post("/instances/${bot.id}/stop", user)
        eventually { assertEquals("Could not stop: daemon is down", reload(bot).lastError) }
        assertEquals(InstanceStatus.RUNNING, reload(bot).status)
    }

    @Test
    fun `writes the settings of the points miner`() {
        val bot = start(createPointsBot())
        val script = properties.instancesDir.resolve(bot.id).resolve("run.py").readText()
        assertContains(script, """username="me"""")
        assertContains(script, """["One","two"]""")
        assertContains(script, "make_predictions=False")
        assertFalse('@' in script)
        assertNull(docker.specs[bot.containerName]?.publishedPort)

        patch(
            "/instances/${bot.id}",
            user,
            """{"name": " Main ", "points_settings": ${pointsSettings(betPercent = 10)}}""",
        ).andExpect {
            status { isOk() }
            jsonPath("$.name") { value("Main") }
            jsonPath("$.streamers.length()") { value(2) }
            jsonPath("$.restart_required") { value(true) }
            jsonPath("$.points_settings.bet_strategy") { value("high_odds") }
        }
        val changed = pointsBot.renderScript(reload(bot))
        assertContains(changed, """DROPS", "SUBSCRIBED", "POINTS_ASCENDING""")
        assertContains(changed, "chat=ChatPresence.NEVER")
        assertContains(changed, "make_predictions=True")
        assertContains(changed, "strategy=Strategy.HIGH_ODDS")
        assertContains(changed, "percentage=10,")
        assertContains(changed, "community_goals=True")
        assertContains(changed, "bet_max_users = None")
        val invalid = """{"points_settings": ${pointsSettings(betPercent = 101)}}"""
        patch("/instances/${bot.id}", user, invalid).andExpect { status { isBadRequest() } }
        patch("/instances/${bot.id}", user, """{"claim_settings": {"steam_dlcs": true}}""")
            .andExpect { status { isBadRequest() } }
        patch("/instances/${bot.id}", user, """{"stores": ["gog"]}""").andExpect { status { isBadRequest() } }
        patch("/instances/${bot.id}", user, """{"streamers": ["not valid"]}""").andExpect { status { isBadRequest() } }
    }

    @Test
    fun `passes the settings to the games bot`() {
        enableDiscord()
        val bot = start(createGamesBot())
        assertEquals(listOf(GameStore.GOG, GameStore.PRIME), bot.stores)

        fun environment() = docker.specs.getValue(bot.containerName).environment
        val expected = mapOf(
            // LootPanel claims at GOG itself, although nobody has logged in there yet.
            "STORES" to "prime",
            "SCHEDULER_HOURS" to "24",
            "RUN_ON_STARTUP" to "true",
            "STEAM_CLAIM_DLC" to "false",
            "STEAM_SEARCH" to "true",
            "VNC_LOGIN_TIMEOUT" to "1800",
            "NOTIFY_LOGIN_REQUEST" to "false",
            "NOTIFY_ERRORS" to "false",
        )
        assertEquals(expected, environment().filterKeys { it in expected })

        val changes = """{"claim_settings": {"daily_at": "18:05", "steam_dlcs": true, "steam_search": false,
            "epic_android": false, "epic_ios": true, "microsoft_dlcs": false, "login_minutes": 5}}"""
        patch("/instances/${bot.id}", user, changes).andExpect {
            jsonPath("$.claim_settings.daily_at") { value("18:05") }
            jsonPath("$.restart_required") { value(true) }
        }
        post("/instances/${bot.id}/restart", user)
        eventually { assertEquals("300", environment()["VNC_LOGIN_TIMEOUT"]) }
        val changed = mapOf(
            "STEAM_CLAIM_DLC" to "true",
            "STEAM_SEARCH" to "false",
            "MS_CLAIM_DLC" to "false",
        )
        assertEquals(changed, environment().filterKeys { it in changed })
    }

    @Test
    fun `owners can only choose a longer interval than the admin`() {
        val bot = createGamesBot()

        fun choose(settings: String) =
            patch(
                "/instances/${bot.id}",
                user,
                """{"claim_settings": {$settings, "steam_dlcs": false, "steam_search": true,
                "epic_android": false, "epic_ios": false, "microsoft_dlcs": false,
                "login_minutes": 30}}""",
            )
        choose(""""interval_hours": 11""").andExpect { status { isBadRequest() } }
        choose(""""interval_hours": 48""").andExpect {
            jsonPath("$.claim_settings.interval_hours") { value(48) }
            jsonPath("$.shortest_interval_hours") { value(12) }
        }
        jdbc.sql("UPDATE panel_settings SET games_interval_hours = 48").update()
        choose(""""daily_at": "18:00"""").andExpect { status { isBadRequest() } }
        // The limit is higher now, but that is no reason to refuse other changes.
        jdbc.sql("UPDATE panel_settings SET games_interval_hours = 72").update()
        choose(""""interval_hours": 48""").andExpect { status { isOk() } }
    }

    @Test
    fun `stops a bot that was starting when its owner was blocked`() {
        val admin = createUser("admin", UserRole.ADMIN)
        val bot = createDropsBot()
        docker.onRun = {
            patch("/admin/users/${user.id}/blocked", admin, """{"blocked": true}""")
                .andExpect { status { isOk() } }
        }
        post("/instances/${bot.id}/start", user)
        eventually {
            assertEquals(ContainerPhase.STOPPED, docker.states.getValue(bot.containerName).phase)
            assertEquals(InstanceStatus.STOPPED, reload(bot).status)
        }
    }

    @Test
    fun `stops containers that should not run`() {
        val running = start(createDropsBot())
        val stopped = createDropsBot()
        val unknown = "miner-${UUID.randomUUID()}"
        val foreign = "miner-${UUID.randomUUID()}"
        listOf(stopped.containerName, unknown, foreign).forEach {
            docker.states[it] = ContainerState(it, ContainerPhase.RUNNING, 0, 0, "image")
        }
        listOf(stopped.containerName, unknown).forEach {
            properties.instancesDir.resolve(it.removePrefix("miner-")).createDirectories()
        }
        strayContainers.stop()
        val stillRunning = docker.states.values.filter { it.phase == ContainerPhase.RUNNING }.map { it.name }
        assertEquals(setOf(running.containerName, foreign), stillRunning.toSet())
    }

    @Test
    fun `publishes the state of today, not the one from before`() {
        val old = start(createDropsBot())
        assertTrue(updates.publish(old))
        post("/instances/${old.id}/restart", user)
        eventually {
            assertEquals(InstanceStatus.RUNNING, reload(old).status)
            assertFalse(updates.publish(old))
        }
    }

    @Test
    fun `counts the channel points of each day`() {
        val bot = start(createPointsBot())

        fun report(points: Int) = dataFile(bot, "points.json").writeText(
            """{"streamers": {"one": {"points": $points, "online": true}, "two": {"points": 0, "online": false}},
                "earned": {"WATCH": 40, "CLAIM": 50, "NEW_REASON": 1}}""",
        )
        report(1000)
        monitor.check()
        jdbc.sql("UPDATE channel_points SET day = day - 1").update()
        report(1100)
        monitor.check()
        report(1250)
        monitor.check()

        get("/instances/${bot.id}/points", user).andExpect {
            jsonPath("$.streamers[0].name") { value("One") }
            jsonPath("$.streamers[0].points") { value(1250) }
            jsonPath("$.streamers[0].online") { value(true) }
            jsonPath("$.streamers[0].today") { value(250) }
            jsonPath("$.streamers[1].points") { value(null) }
            jsonPath("$.days.length()") { value(30) }
            jsonPath("$.days[29].change") { value(250) }
            jsonPath("$.earned[0].source") { value("bonus") }
            jsonPath("$.earned[2].source") { value("other") }
        }
    }

    @Test
    fun `lists and reports drops that the points bot claims along the way`() {
        enableDiscord()
        val bot = start(createPointsBot())

        fun entry(reward: String, time: Instant) = """{"id": "1#2#$time", "claimed_at": "$time", "drop_name": "Day 1",
            "benefits": ["$reward"], "campaign": "Cup", "game": "Rust"}"""
        val old = entry("Hat", Instant.now() - Duration.ofDays(2))
        val new = entry("Skin", Instant.now())
        val never = """{"drop_name": "Never", "claimed_at": "+1000000000-01-01T00:00:00Z"}"""
        val zero = entry("Hat\\u0000", Instant.now() - Duration.ofDays(3))
        dataFile(bot, "drops.json").writeText("""{"entries": [$old, {"drop_name": "Broken"}, $never, $zero, $new]}""")
        repeat(2) { monitor.check() }

        get("/instances/${bot.id}/drops", user).andExpect {
            jsonPath("$.length()") { value(3) }
            jsonPath("$[0].reward") { value("Skin") }
            jsonPath("$[1].game") { value("Rust") }
            jsonPath("$[2].reward") { value("Hat") }
        }
        post("/leaderboard/chest", user) // The list is kept for a while, but not after this.
        get("/leaderboard", user).andExpect { jsonPath("$[0].total.drops") { value(3) } }
        eventually { assertEquals(1, discord.messages.size) }
        assertContains(discord.messages.single(), "New drops: Skin")
        val games = createGamesBot()
        get("/instances/${games.id}/drops", user).andExpect { status { isBadRequest() } }
    }

    @Test
    fun `counts a drop once that two bots with the same account tell`() {
        enableDiscord()
        val points = start(createPointsBot())
        val drops = createDropsBot()
        // Earlier in the last full hour, which is the one that is paid.
        val time = Instant.now().truncatedTo(ChronoUnit.HOURS) - Duration.ofMinutes(5)

        fun entry(id: String, at: Instant) = """{"id": "$id", "claimed_at": "$at", "drop_name": "Hat"}"""
        // Two drops may have the same name.
        val noted = listOf("7#c#a", "7#c#b").mapIndexed { index, id -> entry(id, time.plusMillis(index.toLong())) }
        dataFile(points, "drops.json").writeText("""{"entries": $noted}""")
        monitor.check()
        eventually { assertEquals(1, discord.messages.size) }

        val history = listOf(entry("a", time.plusSeconds(5)), entry("c", time.plusSeconds(6)))
        dataFile(drops, "drop_history.json").writeText("""{"entries": $history}""")
        post("/leaderboard/chest", user)
        get("/leaderboard", user).andExpect { jsonPath("$[0].total.drops") { value(3) } }
        get("/instances/${drops.id}/drops", user).andExpect {
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].drop_id") { doesNotExist() }
        }
        val claimed = dropsReader.read(drops.id)
        assertEquals(listOf("c"), claimed.filterNot { claimedDrops.isRepeat(drops.id, it) }.map { it.dropId })
        recorder.record(reload(drops), claimed)
        eventually { assertEquals(2, discord.messages.size) }
        assertEquals(1, discord.messages.last().split("Hat").size - 1)
    }

    @Test
    fun `lists claimed drops`() {
        val bot = createDropsBot()
        get("/instances/${bot.id}/drops", user).andExpect { jsonPath("$.length()") { value(0) } }
        dataFile(bot, "drop_history.json").writeText(
            """{"version": 1, "entries": [
                {"game": "Rust", "drop_name": "Day 1", "benefits": [], "campaign": "Skins",
                 "claimed_at": "2026-01-01T10:00:00.123456+00:00"},
                {"game": "Valorant", "drop_name": "Day 2", "benefits": ["Spray", "Card"], "campaign": "Cup",
                 "claimed_at": "2026-01-02T10:00:00+00:00"},
                {"game": "Broken"}]}""",
        )
        get("/instances/${bot.id}/drops", user).andExpect {
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].reward") { value("Spray, Card") }
            jsonPath("$[1].reward") { value("Day 1") }
            jsonPath("$[1].claimed_at") { value("2026-01-01T10:00:00.123456Z") }
        }
    }

    @Test
    fun `only the owner and admins can use a bot`() {
        val bot = createDropsBot()
        val stranger = createUser("eve")
        get("/instances/${bot.id}", stranger).andExpect { status { isNotFound() } }
        post("/instances/${bot.id}/start", stranger).andExpect { status { isNotFound() } }
        delete("/instances/${bot.id}", stranger).andExpect { status { isNotFound() } }
        get("/instances/${bot.id}/logs", stranger).andExpect { status { isNotFound() } }
        get("/instances", stranger).andExpect { jsonPath("$.length()") { value(0) } }
        get("/instances", createUser("admin", UserRole.ADMIN)).andExpect { jsonPath("$.length()") { value(1) } }
    }

    @Test
    fun `only the owner can open the web UI`() {
        val bot = start(createDropsBot())
        val admin = createUser("admin", UserRole.ADMIN)
        post("/instances/${bot.id}/ui-session", admin).andExpect { status { isForbidden() } }
        val link = JsonMapper().readTree(
            post("/instances/${bot.id}/ui-session", user).andReturn().response.contentAsString,
        ).path("url").asString()
        assertContains(link, ":$UI_PORT/")
        assertContains(link, "/instances/${bot.id}/ui-login?ticket=")

        fun open(link: String) = mvc.get(URI(link).run { URI("$rawPath?$rawQuery") }) {
            header("Host", "localhost:$UI_PORT")
        }
        open(link).andExpect { redirectedUrl("/instances/${bot.id}/ui/") }
        mvc.get(URI(link).run { URI("$rawPath?$rawQuery") }) { header("Host", "localhost") }
            .andExpect { status { isForbidden() } }
        users.save(users.findByUsername("alice")!!.apply { blocked = true })
        open(link).andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `limits the number of bots`() {
        repeat(settings.get().maxBotsPerUser) { createDropsBot() }
        post("/instances", user, """{"miner_type": "TwitchDropsMiner"}""").andExpect { status { isBadRequest() } }
        post("/instances", user, """{"miner_type": "TwitchPointsMiner"}""").andExpect { status { isBadRequest() } }
    }

    @Test
    fun `deletes container and files, but only if Docker works`() {
        val bot = start(createDropsBot())
        val folder = properties.instancesDir.resolve(bot.id)
        docker.daemonError = "daemon is down"
        delete("/instances/${bot.id}", user).andExpect { status { isBadGateway() } }
        assertEquals(InstanceStatus.RUNNING, reload(bot).status)

        docker.daemonError = null
        delete("/instances/${bot.id}", user).andExpect { status { isNoContent() } }
        assertFalse(folder.exists())
        assertNull(docker.states[bot.containerName])
        assertEquals(0, instances.count())
    }

    @Test
    fun `stops a bot that keeps crashing and tells the user`() {
        enableDiscord()
        val bot = start(createDropsBot())
        docker.crash(bot.containerName, restarts = CrashDetector.MAX_RESTARTS - 1)
        monitor.check()
        assertEquals(InstanceStatus.RUNNING, reload(bot).status)
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.crashing") { value(true) } }

        docker.crash(bot.containerName, restarts = CrashDetector.MAX_RESTARTS)
        monitor.check()
        eventually { assertEquals(InstanceStatus.STOPPED, reload(bot).status) }
        assertContains(reload(bot).lastError!!, "crashed too often")
        assertEquals(Duration.ofMinutes(1), Duration.between(reload(bot).lastStoppedAt, reload(bot).retryAt))

        repeat(Instance.RETRY_DELAYS.size) {
            assertTrue(discord.messages.isEmpty())
            retryNow(bot)
            docker.states -= bot.containerName
            monitor.check()
            eventually { assertEquals(InstanceStatus.STOPPED, reload(bot).status) }
        }
        assertNull(reload(bot).retryAt)
        eventually { assertContains(discord.messages.single(), "Drops miner is no longer running") }
        assertEquals(bot.expiresAt, reload(bot).expiresAt)
        assertEquals(0, start(bot).retries)
    }

    @Test
    fun `the server check forgets crashes of a bot that was stopped`() {
        val bot = start(createDropsBot())
        docker.crash(bot.containerName, restarts = CrashDetector.REPEATED_RESTARTS)
        monitor.check()
        assertEquals(CheckLevel.WARNING, botsCheck.run().level)
        post("/instances/${bot.id}/stop", user)
        eventually { assertEquals(InstanceStatus.STOPPED, reload(bot).status) }
        assertEquals(CheckLevel.OK, botsCheck.run().level)
    }

    private fun retryNow(bot: Instance) {
        jdbc.sql(
            "UPDATE miner_instances SET retry_at = now() - interval '1 second' WHERE retry_at IS NOT NULL",
        ).update()
        monitor.check()
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }
    }

    @Test
    fun `a failed bot stays stopped if its owner wants that or its time is over`() {
        val bot = start(createDropsBot())
        docker.states.clear()
        monitor.check()
        // The API only tells the time once the container is gone.
        eventually { assertEquals(InstanceStatus.STOPPED, reload(bot).status) }
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.retry_at") { isNotEmpty() } }
        post("/instances/${bot.id}/stop", user).andExpect { status { isAccepted() } }
        assertNull(reload(bot).retryAt)
        assertNull(reload(bot).lastError)
        post("/instances/${bot.id}/stop", user).andExpect { status { isConflict() } }

        start(bot)
        jdbc.sql("UPDATE miner_instances SET expires_at = now() + interval '30 seconds'").update()
        docker.states.clear()
        monitor.check()
        eventually { assertEquals(InstanceStatus.STOPPED, reload(bot).status) }
        assertNull(reload(bot).retryAt)
    }

    @Test
    fun `a failed bot can be stopped for good while its container still stops`() {
        enableDiscord()
        val bot = start(createDropsBot())
        val mayStop = CountDownLatch(1)
        docker.onStop = { mayStop.await() }
        docker.crash(bot.containerName, restarts = CrashDetector.MAX_RESTARTS)
        try {
            monitor.check()
            assertEquals(InstanceStatus.STOPPING, reload(bot).status)
            get("/instances/${bot.id}", user).andExpect { jsonPath("$.retry_at") { value(null) } }
            post("/instances/${bot.id}/stop", user).andExpect { status { isAccepted() } }
            post("/instances/${bot.id}/stop", user).andExpect { status { isConflict() } }
        } finally {
            mayStop.countDown()
        }
        eventually { assertEquals(InstanceStatus.STOPPED, reload(bot).status) }
        assertNull(reload(bot).retryAt)
        assertNull(reload(bot).lastError)
        assertTrue(discord.messages.isEmpty())
    }

    @Test
    fun `restarts a bot that does not respond any more`() {
        val bot = start(createDropsBot())
        var now = Instant.now()
        val clock = object : Clock() {
            override fun instant() = now

            override fun getZone() = ZoneOffset.UTC

            override fun withZone(zone: ZoneId) = this
        }
        val monitor = InstanceMonitor(instances, lifecycle, docker, emptyList(), CrashingBots(), updates, clock)

        fun check(healthy: Boolean) {
            docker.states.computeIfPresent(bot.containerName) { _, state -> state.copy(healthy = healthy) }
            monitor.check()
            now += Duration.ofMinutes(11)
        }
        // One whose check has never worked is left alone.
        repeat(2) { check(healthy = false) }
        check(healthy = true)
        check(healthy = false)
        assertEquals(InstanceStatus.RUNNING, reload(bot).status)
        check(healthy = false)
        eventually { assertEquals("The bot did not respond any more", reload(bot).lastError) }
        assertNotNull(reload(bot).retryAt)
    }

    @Test
    fun `stops a bot when its time is over, unless its owner extends it`() {
        enableDiscord()
        val bot = start(createDropsBot())
        val month = Duration.ofDays(30)
        assertEquals(month, Duration.between(bot.lastStartedAt, bot.expiresAt).truncatedTo(ChronoUnit.MINUTES))

        jdbc.sql("UPDATE miner_instances SET expires_at = now() - interval '1 minute'").update()
        post("/instances/${bot.id}/extend", createUser("bob")).andExpect { status { isNotFound() } }
        post("/instances/${bot.id}/extend", user).andExpect { status { isOk() } }
        monitor.check()
        assertEquals(InstanceStatus.RUNNING, reload(bot).status)
        assertTrue(reload(bot).expiresAt!! >= bot.expiresAt)

        val extended = reload(bot).expiresAt
        post("/instances/${bot.id}/restart", user).andExpect { status { isAccepted() } }
        eventually {
            assertEquals(InstanceStatus.RUNNING, reload(bot).status)
            assertTrue(reload(bot).lastStartedAt!! > bot.lastStartedAt)
        }
        assertEquals(extended, reload(bot).expiresAt)

        jdbc.sql("UPDATE miner_instances SET expires_at = now() - interval '1 minute'").update()
        monitor.check()
        eventually { assertEquals(InstanceStatus.STOPPED, reload(bot).status) }
        eventually { assertContains(discord.messages.single(), "runtime is over") }
        assertNull(reload(bot).lastError)
        assertTrue(reload(bot).expiresAt!! <= reload(bot).lastStoppedAt)
        post("/instances/${bot.id}/extend", user).andExpect { status { isConflict() } }
        assertTrue(start(bot).expiresAt!! > Instant.now())
    }

    @Test
    fun `only one bot of a user is pinned`() {
        fun pin(id: String, by: User = user, pinned: Boolean = true) =
            put("/instances/$id/pin", by, """{"pinned": $pinned}""")
        val (first, second) = List(2) { createDropsBot() }
        pin(first.id).andExpect { jsonPath("$.pinned") { value(true) } }
        pin(second.id).andExpect { status { isOk() } }
        assertEquals(listOf(false, true), listOf(first, second).map { reload(it).pinned })
        pin(second.id, by = createUser("bob")).andExpect { status { isNotFound() } }
        pin(second.id, by = createUser("boss", UserRole.ADMIN)).andExpect { status { isForbidden() } }
        pin(second.id, pinned = false).andExpect { jsonPath("$.pinned") { value(false) } }
    }

    @Test
    fun `an unreachable daemon changes nothing`() {
        val bot = start(createDropsBot())
        docker.daemonError = "daemon is down"
        monitor.check()
        assertEquals(InstanceStatus.RUNNING, reload(bot).status)

        docker.daemonError = null
        docker.states.clear()
        monitor.check()
        eventually { assertEquals("The bot's container was removed", reload(bot).lastError) }
    }

    @Test
    fun `continues after a restart of the server`() {
        val started = createDropsBot()
        val interrupted = createDropsBot()
        jdbc.sql("UPDATE miner_instances SET status = 'STARTING'").update()
        docker.states[started.containerName] =
            ContainerState(started.containerName, ContainerPhase.RUNNING, 0, 0, "first")
        monitor.check()
        assertEquals(InstanceStatus.RUNNING, reload(started).status)
        assertEquals(InstanceStatus.STOPPED, reload(interrupted).status)
        assertNotNull(reload(interrupted).lastError)
        retryNow(interrupted)

        // Its owner has stopped it.
        jdbc.sql("UPDATE miner_instances SET status = 'STOPPING'").update()
        docker.states.clear()
        monitor.check()
        assertNull(reload(interrupted).retryAt)
    }

    @Test
    fun `shows the Twitch activation until the bot is logged in`() {
        enableDiscord()
        val bot = start(createPointsBot())
        docker.output[bot.containerName] = listOf("\u001b[32mOpen Twitch and enter this code: ABCD1234\u001b[0m")
        repeat(2) { monitor.check() }
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.activation_code") { value("ABCD1234") }
            jsonPath("$.activation_url") { value("https://www.twitch.tv/activate?device-code=ABCD1234") }
        }
        eventually { assertContains(discord.messages.single(), "ABCD1234") }

        // The old code has expired.
        docker.output[bot.containerName] = listOf("enter this code: ABCD1234", "enter this code: WXYZ5678")
        monitor.check()
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.activation_code") { value("WXYZ5678") } }
        Thread.sleep(200)
        assertEquals(1, discord.messages.size)

        docker.output[bot.containerName] =
            listOf("enter this code: WXYZ5678", "Saving cookies to your computer..", "One (1k points) is Offline!")
        monitor.check()
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.activation_code") { value(null) }
            jsonPath("$.unknown_username") { value(false) }
        }
        repeat(2) { missingStreamers.update(setOf("me")) }
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.unknown_username") { value(true) } }
        missingStreamers.update(emptySet())
    }

    @Test
    fun `leaves the stores to LootPanel where it claims itself`() {
        fun connect(bot: Instance, store: GameStore) =
            accounts.save(StoreAccount(bot.id, store, "account $store", "Alice", "DE", null, Instant.now()))
        val bot = createBot("""{"miner_type": "GamesClaimer", "stores": ["epic", "gog", "steam", "prime"]}""")
        connect(bot, GameStore.EPIC)

        fun spec() = docker.specs.getValue(bot.containerName)
        start(bot)
        assertEquals("prime", spec().environment["STORES"])
        assertEquals(emptyList(), spec().command)
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.store_logins[0].state") { value("missed") }
            jsonPath("$.store_logins[0].connected") { value(true) }
        }
        // Nothing of this concerns the container.
        val discounts = """{"claim_settings": {"daily_at": "19:30", "epic_discounts": true, "epic_android": false}}"""
        patch("/instances/${bot.id}", user, discounts).andExpect {
            jsonPath("$.claim_settings.epic_discounts") { value(true) }
            jsonPath("$.restart_required") { value(false) }
        }
        patch("/instances/${bot.id}", user, """{"stores": ["epic"]}""").andExpect {
            jsonPath("$.restart_required") { value(true) }
        }
    }

    @Test
    fun `tells which store waits for a login`() {
        val created =
            createBot("""{"miner_type": "GamesClaimer", "stores": ["gog", "prime", "microsoft", "ubisoft"]}""")
        // Otherwise the bot leaves GOG to LootPanel.
        val bot = start(instances.save(created.apply { signedInStores = listOf(GameStore.GOG) }))
        assertEquals("gog,prime,microsoft,ubisoft", docker.specs.getValue(bot.containerName).environment["STORES"])
        val run = listOf(
            "INFO     Starting claiming run… GOG, Prime Gaming, Microsoft, Ubisoft",
            "INFO     [GOG] \uD83D\uDD13 Signed in as: m***",
            "INFO     [GOG] No free games found to claim.",
            "INFO     [Prime] Open http://localhost:7080/ to finish manually (waiting 1800s).",
        )

        fun shows(vararg expected: String, output: List<String>) {
            docker.output[bot.containerName] = output
            monitor.check()
            get("/instances/${bot.id}", user).andExpect {
                jsonPath("$.store_logins.length()") { value(expected.size) }
                expected.forEachIndexed { index, login ->
                    jsonPath("$.store_logins[$index].store") { value(login.substringBefore(' ')) }
                    jsonPath("$.store_logins[$index].state") { value(login.substringAfter(' ')) }
                }
            }
        }

        val polling = "[12/23/26 16:44:11] DEBUG    [Prime] Luna signed-in check: no account first name on the page"
        shows("gog signed_in", "prime waiting", output = run + polling)
        val captcha = run.take(2) + listOf(
            "WARNING  [GOG] GOG is behind a Cloudflare / captcha human-check – requesting manual solve via VNC.",
            "INFO     [GOG] Open http://localhost:7080/ to finish manually (waiting 1800s).",
            "INFO     Notification sent.",
            "INFO     [GOG] Still waiting for you… 1740s left.",
        )
        shows("gog captcha", output = captcha)
        shows("gog signed_in", output = captcha + "INFO     [GOG] Claimed 'Game' successfully!")

        fun keeps(title: String) = "INFO     [GOG] '$title' waits for you in noVNC until 14:45 UTC: …"
        val onlyKept = "INFO     Waiting for you in noVNC until 14:45 UTC: once you connect, …"
        val kept = captcha + keeps("Don't") + keeps("Game") + "INFO     [GOG] GOG claimer finished."
        shows("gog captcha", output = kept)
        val others = arrayOf("prime not_needed", "microsoft not_needed", "ubisoft not_needed")
        shows("gog captcha", *others, output = kept + onlyKept)
        val oneLeft =
            kept + onlyKept + "INFO     Nobody came for 'Don't' in noVNC, it waits for the next run." + onlyKept
        shows("gog captcha", *others, output = oneLeft)
        val nobodyCame =
            oneLeft + "INFO     Trying once more by itself before the giveaway ends, nobody came in noVNC for 'Game'."
        shows("gog signed_in", *others, output = nobodyCame)
        val userCame =
            kept + onlyKept + "INFO     You opened noVNC, so GOG opens the checkout of 'Don't', 'Game' again."
        shows("gog captcha", *others, output = userCame + "INFO     [GOG] Signed in as: m***")
        shows("gog signed_in", *others, output = userCame + "INFO     [GOG] GOG claimer finished.")
        val blocked =
            captcha + "ERROR    [GOG] Aborting GOG flow due to login failure." +
                "INFO     Claiming run complete."
        shows("gog signed_in", *others, output = blocked)
        val finished = run + listOf(
            "ERROR    [Prime] Aborting Prime Gaming flow due to login failure.",
            "INFO     [Microsoft] Open http://localhost:7080/ to finish manually (waiting 1800s).",
            "INFO     [Microsoft] Signed in as: unknown",
            "INFO     [Ubisoft] No free games found in the Steam store.",
            "INFO     Claiming run complete.",
        )
        shows("gog signed_in", "prime missed", "microsoft signed_in", "ubisoft not_needed", output = finished)
        // The next run leaves out where nobody has logged in, which stays visible.
        shows("gog signed_in", "prime missed", "microsoft signed_in", output = finished + run.first())

        post("/instances/${bot.id}/stop", user)
        eventually { assertEquals(InstanceStatus.STOPPED, reload(bot).status) }
        start(bot)
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.store_logins.length()") { value(2) } }
    }

    @Test
    fun `does not take a login that Steam has not confirmed for one`() {
        enableDiscord()
        val created = createBot("""{"miner_type": "GamesClaimer", "stores": ["steam", "prime"]}""")
        // From before, when it counted as one.
        val bot = start(instances.save(created.apply { signedInStores = listOf(GameStore.STEAM) }))
        docker.output[bot.containerName] = listOf(
            "INFO     Starting claiming run… Steam, Prime Gaming",
            "WARNING  [Steam] Not signed in – redirecting to login page…",
            "INFO     [Steam] Open http://localhost:7080/ to finish manually (waiting 1800s).",
            "WARNING  [Steam] Could not verify login, continuing as unknown",
            "INFO     [Prime] Signed in as: m***",
        )
        monitor.check()
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.store_logins[0].store") { value("steam") }
            jsonPath("$.store_logins[0].state") { value("missed") }
        }
        assertEquals(listOf(GameStore.PRIME), reload(bot).signedInStores)
        // Told once, although nobody saw it waiting and the next game asks again.
        docker.output[bot.containerName] = docker.output.getValue(bot.containerName) +
            "INFO     [Steam] Open http://localhost:7080/ to finish manually (waiting 1800s)."
        monitor.check()
        eventually { assertEquals(1, discord.messages.size) }
    }

    @Test
    fun `keeps a Steam login that the bot does not mention`() {
        val created = createBot("""{"miner_type": "GamesClaimer", "stores": ["steam", "prime"]}""")
        val bot = start(instances.save(created.apply { signedInStores = listOf(GameStore.STEAM) }))
        docker.output[bot.containerName] = listOf(
            "INFO     Starting claiming run… Steam, Prime Gaming",
            "INFO     [Steam] 'Star Ferry' already in library.",
            "INFO     [Prime] Signed in as: m***",
        )
        monitor.check()
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.store_logins[0].state") { value("signed_in") } }
        assertEquals(listOf(GameStore.STEAM, GameStore.PRIME), reload(bot).signedInStores)
    }

    @Test
    fun `opens the login page of a store instead of the bot`() {
        val bot = createGamesBot()
        post("/instances/${bot.id}/login", user, """{"store": "epic"}""").andExpect { status { isBadRequest() } }
        post("/instances/${bot.id}/login/confirm", user).andExpect { status { isConflict() } }
        patch("/instances/${bot.id}", user, """{"stores": ["epic", "gog", "steam"]}""")
        post("/instances/${bot.id}/login", user, """{"store": "epic"}""").andExpect { status { isBadRequest() } }

        post("/instances/${bot.id}/login", user, """{"store": "steam"}""").andExpect {
            status { isAccepted() }
            jsonPath("$.login_store") { value("steam") }
        }
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }
        val command = docker.specs.getValue(bot.containerName).command
        assertEquals("https://store.steampowered.com/login/", command.last())
        assertTrue("--user-data-dir=/fgc/data/browser/steam" in command)
        assertTrue("--ignore-gpu-blocklist" in command)

        post("/instances/${bot.id}/login/confirm", user).andExpect {
            jsonPath("$.store_logins[0].store") { value("steam") }
            jsonPath("$.store_logins[0].state") { value("signed_in") }
        }
        post("/instances/${bot.id}/restart", user)
        eventually {
            assertEquals(InstanceStatus.RUNNING, reload(bot).status)
            assertNull(reload(bot).loginStore)
        }
        assertEquals(emptyList(), docker.specs.getValue(bot.containerName).command)
    }

    private fun gamesDatabase(bot: Instance) =
        JdbcClient.create(DriverManagerDataSource("jdbc:sqlite:${dataFile(bot, "fgc.db")}"))

    private fun saveGames(bot: Instance, vararg rows: String) = gamesDatabase(bot).run {
        sql("CREATE TABLE claimed_games (store, user, title, status, updated_at, url, code, extra)").update()
        for (row in rows) sql("INSERT INTO claimed_games VALUES ($row)").update()
    }

    @Test
    fun `lists claimed games and reports new ones once`() {
        enableDiscord()
        val bot = start(createGamesBot())
        get("/instances/${bot.id}/games", user).andExpect { jsonPath("$.games.length()") { value(0) } }
        val now = LocalDateTime.now(ZoneOffset.UTC).toString().replace('T', ' ')
        saveGames(
            bot,
            "'steam', 'me', 'New Game', 'claimed', '$now', 'https://example.org/new', NULL, NULL",
            "'gog', 'me', 'Old Game', 'claimed', '2020-01-01 12:00:00', NULL, NULL, 'no json'",
            "'epic', 'unknown', 'Owned', 'existed', '2019-01-01 12:00:00', 'javascript:alert(1)', NULL, NULL",
            "'steam', 'me', 'Always free', 'free_to_play', '$now', NULL, NULL, NULL",
            "'steam', 'me', 'DLC without its game', 'failed:missing_base', '$now', NULL, NULL, NULL",
            "'steam', 'me', 'Paid', 'skipped:paid', '$now', NULL, NULL, NULL",
            "'indiegala', 'me', 'IndieGala wheel of fortune', 'claimed', '$now', NULL, NULL, NULL",
            "'aliexpress', 'me', 'Coins', 'claimed', '$now', NULL, NULL, NULL",
        )
        repeat(2) { monitor.check() }
        get("/instances/${bot.id}/games", user).andExpect {
            jsonPath("$.accounts.length()") { value(2) }
            jsonPath("$.games.length()") { value(3) }
            jsonPath("$.games[0].title") { value("New Game") }
            jsonPath("$.games[0].store") { value("steam") }
            jsonPath("$.games[1].time") { value("2020-01-01T12:00:00Z") }
            jsonPath("$.games[2].state") { value("owned") }
            jsonPath("$.games[2].url") { value(null) }
        }
        eventually { assertEquals(listOf("🎁 Claimed: New Game"), discord.messages) }
    }

    @Test
    fun `leaves out missed games and names codes for games that the user already has`() {
        val bot = createGamesBot()
        val now = LocalDateTime.now(ZoneOffset.UTC).toString().replace('T', ' ')
        saveGames(
            bot,
            "'epic', 'me', 'Star Ferry', 'claimed', '2020-01-05 12:00:00', NULL, NULL, NULL",
            "'prime', 'me', 'STAR FERRY', 'claimed', '2020-01-04 12:00:00', NULL, 'ABC', NULL",
            "'prime', 'me', '星', 'claimed', '2020-01-03 12:00:00', NULL, 'DEF', NULL",
            "'epic', 'me', '月', 'claimed', '2020-01-02 12:00:00', NULL, NULL, NULL",
            "'epic', 'me', 'Long over', 'failed', '2020-01-01 12:00:00', NULL, NULL, NULL",
            "'epic', 'me', 'Unknown', 'failed', '$now', NULL, NULL, NULL",
            "'epic', 'me', 'Next try', 'failed', '$now', NULL, NULL, NULL",
        )
        get("/instances/${bot.id}/games", user).andExpect {
            jsonPath("$.games.length()") { value(5) }
            jsonPath("$.games[0].title") { value("Next try") }
            jsonPath("$.games[1].owned_at") { value(null) }
            jsonPath("$.games[2].owned_at") { value("epic") }
            jsonPath("$.games[3].owned_at") { value(null) }
        }
    }

    @Test
    fun `compares what the bots of all users have collected`() {
        createUser("bob")
        val games = "'gog', 'me', 'Old Game', 'claimed', '2020-01-01 12:00:00', NULL, NULL, NULL"
        val now = LocalDateTime.now(ZoneOffset.UTC).toString().replace('T', ' ')
        saveGames(createGamesBot(), games, "'gog', 'me', 'New Game', 'claimed', '$now', NULL, NULL, NULL")
        saveGames(createGamesBot(), games, "'gog', 'me', 'Owned', 'existed', '$now', NULL, NULL, NULL")
        val points = createPointsBot()
        jdbc.sql(
            "INSERT INTO channel_points VALUES (?, 'one', '2020-01-01', 100, 350), (?, 'one', CURRENT_DATE, 350, 400)",
        )
            .params(points.id, points.id).update()

        // Makes the server forget the leaderboard of other tests.
        post("/leaderboard/chest", createUser("carol"))
        jdbc.sql("DELETE FROM opened_chests").update()
        get("/leaderboard", null).andExpect { status { isUnauthorized() } }
        get("/leaderboard", user).andExpect {
            jsonPath("$.length()") { value(1) }
            jsonPath("$[0].username") { value("alice") }
            jsonPath("$[0].total.games") { value(2) }
            jsonPath("$[0].total.points") { value(300) }
            jsonPath("$[0].last_thirty_days.games") { value(1) }
            jsonPath("$[0].last_thirty_days.points") { value(50) }
            // Two games, and 2 for the 250 points of 2020. The 50 of today are not enough.
            jsonPath("$[0].total.xp") { value(82) }
            jsonPath("$[0].level.number") { value(1) }
            jsonPath("$[0].stores") { value(1) }
        }
    }

    @Test
    fun `does not follow links in the folder of a bot`() {
        val other = createGamesBot()
        saveGames(other, "'gog', 'me', 'Secret', 'claimed', '2020-01-01 12:00:00', NULL, NULL, NULL")
        val bot = createGamesBot()
        dataFile(bot, "fgc.db").createSymbolicLinkPointingTo(dataFile(other, "fgc.db"))
        get("/instances/${bot.id}/games", user).andExpect { jsonPath("$.games.length()") { value(0) } }
    }

    @Test
    fun `remembers redeemed codes`() {
        val bot = createGamesBot()
        val path = "/instances/${bot.id}/redeemed-codes"
        val extra = """'{"external_store": "legacy games"}'"""
        saveGames(
            bot,
            "'prime', 'me', 'Game', 'claimed', '2020-01-02 12:00:00', NULL, 'ABC', $extra",
            "'prime', 'me', 'By the bot', 'claimed and redeemed', '2020-01-01 12:00:00', NULL, 'DEF', NULL",
        )

        fun assertRedeemed(expected: Boolean) = get("/instances/${bot.id}/games", user).andExpect {
            jsonPath("$.games[0].redeemed") { value(expected) }
            jsonPath("$.games[0].redeem_on") { value("legacy games") }
            jsonPath("$.games[1].state") { value("claimed") }
            jsonPath("$.games[1].code") { value(null) }
        }
        assertRedeemed(false)
        repeat(2) {
            put(path, user, """{"code": "ABC", "redeemed": true}""").andExpect { status { isNoContent() } }
        }
        assertRedeemed(true)
        put(path, user, """{"code": "ABC", "redeemed": false}""")
        assertRedeemed(false)

        put(path, user, """{"code": "XYZ", "redeemed": true}""").andExpect { status { isNotFound() } }
        put(path, createUser("eve"), """{"code": "ABC", "redeemed": true}""").andExpect { status { isNotFound() } }
    }

    @Test
    fun `links the pages for codes, but nothing else that the bot has written`() {
        val bot = createGamesBot()

        fun game(title: String, code: String, store: String, url: String = "") =
            "'prime', 'me', '$title', 'claimed', " +
                "'2020-01-01 12:00:00', NULL, '$code', '{\"external_store\": \"$store\", \"redeem_url\": \"$url\"}'"
        val promo = "https://promo.legacygames.com/game-prime-deal/"
        saveGames(
            bot,
            game("GOG", "AB12-CD34", "gog", "https://evil.test/"),
            game("No code", "../evil", "gog"),
            game("Legacy", "A", "legacy games", promo),
            game("Other host", "B", "legacy games", "https://evillegacygames.com/"),
            game("Hidden host", "C", "legacy games", "https://legacygames.com@evil.test/"),
            game("Not encrypted", "D", "legacy games", "http://legacygames.com/"),
            game("Script", "E", "legacy games", "javascript:alert(1)"),
            game("Other store", "F", "epic games", promo),
        )
        val games = get("/instances/${bot.id}/games", user).andReturn().response.contentAsString
        val links = JsonPath.read<List<Map<String, String?>>>(games, "$.games")
            .filter { it["redeem_url"] != null }.associate { it["title"] to it["redeem_url"] }
        assertEquals(mapOf<String?, String?>("GOG" to "https://www.gog.com/redeem/AB12-CD34", "Legacy" to promo), links)
    }

    @Test
    fun `tells which new games still have a code to redeem`() {
        enableDiscord()
        // The bot redeems codes for Microsoft itself then.
        val bot = start(createBot("""{"miner_type": "GamesClaimer", "stores": ["prime", "microsoft"]}"""))
        val now = LocalDateTime.now(ZoneOffset.UTC).toString().replace('T', ' ')
        saveGames(
            bot,
            "'prime', 'me', 'One', 'claimed', '$now', NULL, 'A', '{\"external_store\": \"xbox\"}'",
            "'prime', 'me', 'Two', 'claimed', '$now', NULL, 'B', '{\"external_store\": \"gog\"}'",
        )
        monitor.check()
        eventually { assertContains(discord.messages.single(), "🎟️ Redeem the code yourself: Two") }
    }

    @Test
    fun `reminds earlier of codes that expire soon`() {
        enableDiscord()
        val bot = createGamesBot()
        val time = LocalDateTime.now(ZoneOffset.UTC).minusDays(2).toString().replace('T', ' ')
        saveGames(
            bot,
            "'prime', 'me', 'Soon', 'claimed', '$time', NULL, 'A', '{\"external_store\": \"legacy games\"}'",
            "'prime', 'me', 'Later', 'claimed', '$time', NULL, 'B', '{\"external_store\": \"gog\"}'",
        )
        codeReminder.remind()
        eventually { assertEquals(listOf("🎟️ Not redeemed yet: Soon. LootPanel has the codes."), discord.messages) }
    }

    @Test
    fun `shares a code with the others`() {
        val bot = createGamesBot()
        saveGames(bot, "'prime', 'me', 'Game', 'claimed', '2020-01-02 12:00:00', NULL, 'ABC', NULL")
        val bob = createUser("bob")

        fun share(from: User, code: String = "ABC") =
            post("/shop/codes", from, """{"instance_id": "${bot.id}", "code": "$code", "price": 0}""")

        fun isRedeemed(expected: Boolean) =
            get("/instances/${bot.id}/games", user).andExpect { jsonPath("$.games[0].redeemed") { value(expected) } }
        share(bob).andExpect { status { isNotFound() } }
        share(createUser("chief", UserRole.ADMIN)).andExpect { status { isForbidden() } }
        share(user, "XYZ").andExpect { status { isNotFound() } }
        val first = share(user).andExpect { status { isCreated() } }.andReturn().response.contentAsString
        isRedeemed(true)
        share(user).andExpect { status { isConflict() } }
        delete("/shop/offers/${JsonPath.read<String>(first, "$.id")}", user).andExpect { status { isNoContent() } }
        isRedeemed(false)

        val id: String = JsonPath.read(share(user).andReturn().response.contentAsString, "$.id")
        post("/shop/rewards/$id/buy", bob, """{"price": 0}""").andExpect {
            status { isCreated() }
            jsonPath("$.content") { value("ABC") }
        }
        isRedeemed(true)
        // Without the tick it is still sold.
        put("/instances/${bot.id}/redeemed-codes", user, """{"code": "ABC", "redeemed": false}""")
        isRedeemed(false)
        share(user).andExpect { status { isConflict() } }
    }

    @Test
    fun `reminds once of codes that wait for days`() {
        enableDiscord()
        val bot = createGamesBot()
        val now = LocalDateTime.now(ZoneOffset.UTC).toString().replace('T', ' ')
        val codes = (1..7).map {
            "'prime', 'me', 'Game $it', 'claimed', '2020-01-0$it 12:00:00', NULL, 'CODE$it', NULL"
        }
        saveGames(
            bot,
            "'prime', 'me', 'New', 'claimed', '$now', NULL, 'NEW', NULL",
            "'prime', 'me', 'By the bot', 'claimed and redeemed', '2020-01-01 12:00:00', NULL, 'DEF', NULL",
            "'steam', 'me', 'No code', 'claimed', '2020-01-01 12:00:00', NULL, NULL, NULL",
            *codes.toTypedArray(),
        )
        put("/instances/${bot.id}/redeemed-codes", user, """{"code": "CODE7", "redeemed": true}""")
        put("/account/notifications", user, """{"muted": ["codes"]}""")
        codeReminder.remind()
        put("/account/notifications", user, """{"muted": []}""")
        repeat(2) { codeReminder.remind() }
        val text = "🎟️ Not redeemed yet: Game 6, Game 5, Game 4, Game 3, Game 2, 1 more. LootPanel has the codes."
        eventually { assertEquals(listOf(text), discord.messages) }
    }

    @Test
    fun `streams the console and offers it as a file`() {
        val bot = createDropsBot()
        docker.output[bot.containerName] = listOf("\u001b[31mred\u001b[0m\u001b[2K", "", "plain")
        val stream = get("/instances/${bot.id}/logs", user).andReturn().response.contentAsString
        assertEquals(": keepalive\n\ndata: \u001b[31mred\u001b[0m\n\ndata: plain\n\nevent: end\ndata: \n\n", stream)

        val download = get("/instances/${bot.id}/logs/download", user).andReturn()
        assertEquals("red\nplain\n", download.response.contentAsString)
    }

    @Test
    fun `accepts only Discord webhooks`() {
        for (url in listOf(
            "https://example.org/api/webhooks/1/a",
            "https://discord.com.example.org/api/webhooks/1/a",
        )) {
            call(HttpMethod.PUT, "/account/discord-webhook", user, """{"url": "$url"}""")
                .andExpect { status { isBadRequest() } }
        }
        post("/account/discord-webhook/test", user).andExpect { status { isConflict() } }
        enableDiscord()
        post("/account/discord-webhook/test", user).andExpect { status { isNoContent() } }
        assertEquals(1, discord.messages.size)
    }

    @Test
    fun `reports the usage of running bots`() {
        val bot = createDropsBot()
        get("/instances/${bot.id}/stats", user).andExpect { status { isConflict() } }
        start(bot)
        get("/instances/${bot.id}/stats", user).andExpect { jsonPath("$.memory_limit_bytes") { value(2048) } }
        assertEquals(BotType.TWITCH_DROPS, bot.type)
    }
}
