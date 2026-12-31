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
