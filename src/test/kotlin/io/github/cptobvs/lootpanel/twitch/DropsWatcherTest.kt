package io.github.cptobvs.lootpanel.twitch

import com.jayway.jsonpath.JsonPath
import com.sun.net.httpserver.HttpServer
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.instance.DropsOutlooks
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
import io.github.cptobvs.lootpanel.instance.UnlinkedGames
import io.github.cptobvs.lootpanel.notification.DropsClaimed
import io.github.cptobvs.lootpanel.notification.GamesNotLinked
import io.github.cptobvs.lootpanel.notification.Notification
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.results.ClaimedDropRepository
import io.github.cptobvs.lootpanel.results.DropRecorder
import io.github.cptobvs.lootpanel.user.User
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationEventPublisher
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.assertEquals

class DropsWatcherTest : IntegrationTest() {
    @Autowired private lateinit var miner: DropsMinerClient

    @Autowired private lateinit var drops: ClaimedDropRepository

    @Autowired private lateinit var unlinkedGames: UnlinkedGames

    @Autowired private lateinit var outlooks: DropsOutlooks

    @Autowired private lateinit var told: ToldCampaignRepository

    @Autowired private lateinit var updates: InstanceUpdates

    private lateinit var user: User
    private lateinit var bot: Instance
    private lateinit var api: HttpServer

    /** By path. The miner answers 401 to everything else, as it does with a password. */
    private val answers = ConcurrentHashMap<String, String>()
    private val news = mutableListOf<Notification>()
    private val now = Instant.now()

    @BeforeEach
    fun startBot() {
        user = createUser("alice")
        post("/instances", user, """{"miner_type": "TwitchDropsMiner"}""").andExpect { status { isCreated() } }
        bot = instances.findByUserIdOrderByCreatedAt(user.id).single()
        post("/instances/${bot.id}/start", user)
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }
        bot = reload(bot)
        api = HttpServer.create(InetSocketAddress(InetAddress.ofLiteral("127.0.0.1"), bot.port!!), 0).apply {
            createContext("/api/") { exchange ->
                exchange.use {
                    val answer = answers[it.requestURI.path.removePrefix("/api/")]
                    val body = answer.orEmpty().toByteArray()
                    it.sendResponseHeaders(if (answer == null) 401 else 200, body.size.toLong())
                    it.responseBody.write(body)
                }
            }
            start()
        }
    }

    @AfterEach
    fun stopApi() = api.stop(0)

    private fun watcherAt(time: Instant): DropsWatcher {
        val events = ApplicationEventPublisher { news += (it as UserNotification).notification }
        val clock = Clock.fixed(time, ZoneOffset.UTC)
        val recorder = DropRecorder(drops, events, clock)
        return DropsWatcher(miner, recorder, unlinkedGames, outlooks, told, updates, events, clock)
    }

    /** With a new watcher, as after a restart of LootPanel. */
    private fun check() = watcherAt(now).check(bot)

    private fun entry(name: String, claimedAt: Instant) =
        """{"claimed_at": "$claimedAt", "game": "Rust", "campaign": "Week 1", "benefits": ["$name"]}"""

    private fun campaign(id: String, game: String, linked: Boolean, drop: String) =
        """{"id": "$id", "game_name": "$game", "active": true, "linked": $linked, "drops": [$drop],
            "link_url": "https://evil.example"}"""

    private fun drop(type: String, claimed: Boolean = false) =
        """{"is_claimed": $claimed, "is_ignored": false, "benefits": [{"name": "Hat", "type": "$type"}]}"""

    private fun assertUnlinked(vararg games: String) {
        val answer = get("/instances/${bot.id}", user).andReturn().response.contentAsString
        assertEquals(games.toList(), JsonPath.read<List<String>>(answer, "$.unlinked_games"))
    }

    @Test
    fun `tells once about each new drop`() {
        val recent = entry("Hat", now - Duration.ofHours(1))
        answers["history"] = """{"total": 2, "entries": [$recent, ${entry("Old", now - Duration.ofDays(3))}]}"""
        repeat(2) { check() }
        assertEquals(listOf<Notification>(DropsClaimed(listOf("Hat"))), news)

        answers["history"] = "[]"
        check()
        answers -= "history"
        check()
        assertEquals(1, news.size)
    }

    @Test
    fun `asks the miner only every few minutes`() {
        val watcher = watcherAt(now)
        watcher.check(bot)
        answers["history"] = """{"entries": [${entry("Hat", now)}]}"""
        watcher.check(bot)
        assertEquals(emptyList(), news)
    }

    @Test
    fun `tells when there is nothing to do and what there would be`() {
        val item = drop("DIRECT_ENTITLEMENT")
        val others = """${campaign(
            "c1",
            "Fable",
            linked = true,
            item,
        )}, ${campaign("c2", "Halo", linked = false, item)},
            ${campaign("c3", "Portal", linked = false, drop("BADGE"))}"""
        answers["settings"] = """{"games_to_watch": ["Rust", "Halo"]}"""
        answers["campaigns"] = """{"campaigns": [$others, ${campaign("c4", "Rust", true, drop("BADGE", true))}]}"""
        check()
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.unlinked_games[0]") { value("Halo") }
            jsonPath("$.drops_outlook.chosen.length()") { value(1) }
            jsonPath("$.drops_outlook.chosen[0]") { value("Rust") }
            jsonPath("$.drops_outlook.suggestions.length()") { value(2) }
            jsonPath("$.drops_outlook.suggestions[0]") { value("Fable") }
        }
        answers["campaigns"] = """{"campaigns": [$others, ${campaign("c5", "RUST", true, item)}]}"""
        check()
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.drops_outlook") { value(null) } }
    }

    @Test
    fun `shows what the bot is watching and watches another channel`() {
        fun channel(id: Int, name: String, watching: Boolean) = """{"id": $id, "name": "$name", "game": "Rust",
            "viewers": 7, "online": true, "drops_enabled": true, "watching": $watching}"""

        fun progress(name: String, minutes: Int, claimed: Boolean) = """{"is_claimed": $claimed,
            "is_mineable": ${!claimed}, "current_minutes": $minutes, "required_minutes": 60,
            "progress": ${minutes / 60.0}, "benefits": [{"name": "$name", "type": "BADGE"}]}"""
        get("/instances/${bot.id}/now", user).andExpect { jsonPath("$.watching.length()") { value(0) } }
        answers["channels"] = """{"channels": [${channel(1, "mira", false)}, ${channel(2, "fee", true)}]}"""
        answers["status"] = """{"manual_mode": {"active": true}}"""
        answers["campaigns"] = """{"campaigns": [${campaign("c1", "Rust", true, progress("Cap", 0, false))},
            ${campaign("c2", "Rust", true, progress("Hat", 60, true) + "," + progress("Coat", 15, false))}]}"""
        get("/instances/${bot.id}/now", user).andExpect {
            jsonPath("$.watching[0].name") { value("fee") }
            jsonPath("$.channels.length()") { value(1) }
            jsonPath("$.channels[0].id") { value(1) }
            jsonPath("$.chosen") { value(true) }
            jsonPath("$.campaign.drops.length()") { value(2) }
            jsonPath("$.campaign.drops[1].reward") { value("Coat") }
            jsonPath("$.campaign.drops[1].minutes") { value(15) }
        }
        val channel = "/instances/${bot.id}/channel"
        put(channel, user, """{"channel_id": 1}""").andExpect { status { isBadGateway() } }
        answers["channels/select"] = """{"success": true}"""
        put(channel, user, """{"channel_id": 1}""").andExpect { status { isNoContent() } }
        put(channel, createUser("bob"), """{"channel_id": 1}""").andExpect { status { isNotFound() } }
        put(channel, user, """{"channel_id": null}""").andExpect { status { isBadGateway() } }
        answers["status"] = """{"manual_mode": {"active": false}}"""
        put(channel, user, """{"channel_id": null}""").andExpect { status { isNoContent() } }
    }

    @Test
    fun `tells once when a chosen game is not linked`() {
        val unlinked = campaign("c1", "Rust", linked = false, drop("DIRECT_ENTITLEMENT"))
        answers["settings"] = """{"games_to_watch": ["rust", "Fable", "Halo", "Portal"], "proxy": "secret"}"""
        answers["campaigns"] = """{"campaigns": [$unlinked,
            ${campaign("c2", "Fable", linked = true, drop("DIRECT_ENTITLEMENT"))},
            ${campaign("c3", "Halo", linked = false, drop("BADGE"))},
            ${campaign("c4", "Portal", linked = false, drop("DIRECT_ENTITLEMENT", claimed = true))},
            ${campaign("c5", "Not chosen", linked = false, drop("DIRECT_ENTITLEMENT"))}]}"""
        assertUnlinked()
        repeat(2) { check() }
        assertUnlinked("Rust")
        assertEquals(listOf<Notification>(GamesNotLinked(listOf("Rust"))), news)

        // Without an answer everything stays as it is.
        answers -= "campaigns"
        check()
        assertUnlinked("Rust")
        answers["campaigns"] = """{"campaigns": [${unlinked.replace("\"linked\": false", "\"linked\": true")}]}"""
        check()
        assertUnlinked()

        answers["campaigns"] = """{"campaigns": [$unlinked, ${unlinked.replace("c1", "c6")}]}"""
        answers["settings"] = """{"games_to_watch": []}"""
        check()
        assertUnlinked()
        assertEquals(1, news.size)
    }
}
