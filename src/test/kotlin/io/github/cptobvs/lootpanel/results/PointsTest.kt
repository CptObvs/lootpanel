package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.bot.TwitchPointsBot
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.instance.IdleBots
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
import io.github.cptobvs.lootpanel.instance.MissingStreamers
import io.github.cptobvs.lootpanel.instance.OutdatedBots
import io.github.cptobvs.lootpanel.instance.TwitchActivations
import io.github.cptobvs.lootpanel.notification.BotEarnsNothing
import io.github.cptobvs.lootpanel.notification.Notification
import io.github.cptobvs.lootpanel.notification.PointsGoalReached
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.user.User
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationEventPublisher
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PointsTest : IntegrationTest() {
    @Autowired private lateinit var reader: PointsReader

    @Autowired private lateinit var idleBots: IdleBots

    @Autowired private lateinit var activations: TwitchActivations

    @Autowired private lateinit var bots: Bots

    @Autowired private lateinit var updates: InstanceUpdates

    @Autowired private lateinit var history: PointsHistoryRepository

    @Autowired private lateinit var goals: PointsGoalRepository

    @Autowired private lateinit var missing: MissingStreamers

    @Autowired private lateinit var outdatedBots: OutdatedBots

    @Autowired private lateinit var pointsBot: TwitchPointsBot

    private lateinit var user: User
    private lateinit var bot: Instance
    private val news = mutableListOf<Notification>()
    private val events = ApplicationEventPublisher {
        (it as? UserNotification)?.let { sent ->
            news += sent.notification
        }
    }

    private var now = Instant.now()
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)

        override fun instant() = now
    }

    @BeforeEach
    fun startBot() {
        user = createUser("alice")
        post(
            "/instances",
            user,
            """{"miner_type": "TwitchPointsMiner", "twitch_username": "alice", "streamers": ["Mira", "fee"]}""",
        ).andExpect { status { isCreated() } }
        bot = instances.findByUserIdOrderByCreatedAt(user.id).single()
        post("/instances/${bot.id}/start", user)
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }
        bot = reload(bot)
    }

    private fun report(points: Long, online: Boolean = true) =
        properties.instancesDir.resolve(bot.id).resolve("data").createDirectories().resolve("points.json")
            .writeText("""{"streamers": {"mira": {"points": $points, "online": $online}}}""")

    @Test
    fun `uses the small miner if the owner wants to save memory`() {
        put("/instances/${bot.id}/streamers/mira/goal", user, """{"title": "Song", "cost": 1500}""")
        patch("/instances/${bot.id}", user, """{"points_settings": {"lightweight": true, "follow_raids": false}}""")
            .andExpect { jsonPath("$.restart_required") { value(true) } }
        val spec = pointsBot.prepare(reload(bot))
        assertEquals(properties.bots.images.lightPoints, spec.image)
        assertEquals(
            """{"username":"alice","streamers":["mira","fee"],"goals":{"mira":1500},"priority":"list_order",""" +
                """"subscribed_first":false,"claim_drops":true,"follow_raids":false}""",
            spec.files.single().content,
        )
    }

    @Test
    fun `tells once when there are enough points for a reward`() {
        val watcher = PointsWatcher(reader, history, goals, events, properties, clock)
        val goal = "/instances/${bot.id}/streamers/mira/goal"
        report(1000)
        watcher.check(bot)
        jdbc.sql("UPDATE channel_points SET day = day - 1").update()
        report(1200)
        watcher.check(bot)
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.restart_required") { value(false) } }
        put(goal, user, """{"title": "Song", "cost": 1500}""").andExpect { status { isNoContent() } }
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.restart_required") { value(true) } }
        watcher.check(bot)
        get("/instances/${bot.id}/points", user).andExpect {
            jsonPath("$.streamers[0].goal.title") { value("Song") }
            jsonPath("$.streamers[0].goal.cost") { value(1500) }
            jsonPath("$.streamers[0].goal.days_left") { value(3) } // 200 points in two days
            jsonPath("$.streamers[1].goal") { value(null) }
        }
        assertEquals(emptyList(), news)

        report(1500)
        repeat(2) { watcher.check(bot) }
        assertEquals(listOf<Notification>(PointsGoalReached("Mira", "Song", 1500)), news)
        // Small bets of the miner do not start it again, spending does.
        report(1400)
        watcher.check(bot)
        report(1500)
        watcher.check(bot)
        assertEquals(1, news.size)
        report(0)
        watcher.check(bot)
        report(10)
        watcher.check(bot)
        report(1600)
        watcher.check(bot)
        assertEquals(2, news.size)

        delete(goal, user).andExpect { status { isNoContent() } }
        get("/instances/${bot.id}/points", user).andExpect { jsonPath("$.streamers[0].goal") { value(null) } }
        put(goal, user, """{"title": null, "cost": 0}""").andExpect { status { isBadRequest() } }
        put(goal.replace("mira", "other"), user, """{"title": null, "cost": 5}""")
            .andExpect { status { isNotFound() } }
        put(goal, createUser("bob"), """{"title": null, "cost": 5}""").andExpect { status { isNotFound() } }
    }

    @Test
    fun `shows the streams that count and the drops they bring`() {
        report(1000)
        get("/instances/${bot.id}/now", user).andExpect { jsonPath("$.watching.length()") { value(0) } }
        properties.instancesDir.resolve(bot.id).resolve("data/points.json").writeText(
            """{"streamers": {}, "watching": ["mira", "fee", "other"], "campaign": {"name": "Week 1",
                "game_name": "Rust", "ends_at": "2027-01-02T15:00:00+00:00", "drops": [
                {"benefits": [{"name": "Sub"}], "required_minutes": 0},
                {"benefits": [{"name": "Hat"}], "current_minutes": 90, "required_minutes": 60, "is_claimed": true}]}}""",
        )
        get("/instances/${bot.id}/now", user).andExpect {
            jsonPath("$.watching.length()") { value(2) }
            jsonPath("$.campaign.game") { value("Rust") }
            jsonPath("$.campaign.drops.length()") { value(1) }
            jsonPath("$.campaign.drops[0].minutes") { value(60) }
        }
        get("/instances/${bot.id}/now", createUser("bob")).andExpect { status { isNotFound() } }
    }

    @Test
    fun `notices a bot that still runs an older script`() {
        fun isOutdated(expected: Boolean) {
            outdatedBots.refresh()
            get("/instances/${bot.id}", user).andExpect { jsonPath("$.update_available") { value(expected) } }
        }
        goals.save(bot.id, "mira", PointsGoal(null, 1500, reached = false))
        isOutdated(false)
        val script = properties.instancesDir.resolve(bot.id).resolve("run.py")
        script.writeText(script.readText().replace("def record_drops", "def something_else"))
        isOutdated(true)
    }

    /** Runs that part of the script with made-up streamers, where Python is installed. The CI has it. */
    @Test
    fun `leaves streamers with enough points while others need some`() {
        goals.save(bot.id, "mira", PointsGoal(null, 1500, reached = false))
        val script = pointsBot.renderScript(bot)
        assertContains(script, """goals = {"mira":1500}""")
        val function = script.substringAfter("def leave_saved_up").substringBefore("\ndef ")
        val check = """
            |from types import SimpleNamespace as New
            |goals = {"mira": 1500}
            |def leave_saved_up$function
            |def limit(points, *others):
            |    mira = New(username="mira", is_online=True, channel_points=points, settings=New(points_limit=False))
            |    others = [New(username="fee", is_online=o, channel_points=p, settings=New()) for o, p in others]
            |    leave_saved_up([mira, *others])
            |    return mira.settings.points_limit
            |assert limit(1500, (True, 10)) == 1499
            |assert limit(100, (False, 10)) == 1499
            |assert limit(1500, (False, 10)) is False
            |assert limit(1500, (True, 0)) is False
            |assert limit(1500) is False
        """.trimMargin()
        val python = try {
            ProcessBuilder("python3", "-c", check).redirectErrorStream(true).start()
        } catch (_: IOException) {
            return assumeTrue(false, "Python is not installed")
        }
        assertEquals("", python.inputReader().readText())
        assertEquals(0, python.waitFor())
    }

    @Test
    fun `notices when a running bot gets no points although somebody is live`() {
        val watcher = IdleWatcher(reader, idleBots, activations, bots, updates, events, clock)

        fun checkAfter(hours: Long) {
            now += Duration.ofHours(hours)
            watcher.check(bot)
        }
        report(1000)
        checkAfter(0)
        checkAfter(2)
        assertNull(idleBots[bot])
        checkAfter(2)
        assertNotNull(idleBots[bot])
        checkAfter(1)
        assertIs<BotEarnsNothing>(news.single())
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.idle_since") { isNotEmpty() } }

        report(1010)
        checkAfter(1)
        assertNull(idleBots[bot])
        report(1010, online = false)
        checkAfter(9)
        report(1010)
        checkAfter(1)
        assertNull(idleBots[bot])
        checkAfter(4)
        assertNotNull(idleBots[bot])
        assertEquals(1, news.size)
    }

    @Test
    fun `marks streamers that Twitch does not know twice in a row`() {
        fun isMissing(expected: Boolean) = get("/instances/${bot.id}/points", user)
            .andExpect { jsonPath("$.streamers[0].missing") { value(expected) } }
        missing.update(setOf("mira"))
        isMissing(false)
        missing.update(setOf("mira"))
        isMissing(true)
        missing.update(emptySet())
        isMissing(false)
    }
}
