package io.github.cptobvs.lootpanel.steam

import com.sun.net.httpserver.HttpServer
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.bot.BotKeys
import io.github.cptobvs.lootpanel.bot.SteamBot
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceMonitor
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.user.User
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.readText
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SteamTest : IntegrationTest() {
    @Autowired private lateinit var monitor: InstanceMonitor

    @Autowired private lateinit var keys: BotKeys

    @Autowired private lateinit var steamBot: SteamBot

    @MockitoBean private lateinit var offers: SteamOffers

    private lateinit var user: User
    private lateinit var bot: Instance
    private lateinit var api: HttpServer
    private val requests = CopyOnWriteArrayList<String>()
    private val skipped = ConcurrentHashMap.newKeySet<Long>()

    @Volatile private var state = LOGGED_OUT

    @Volatile private var games = ""

    @Volatile private var license = "OK/NoDetail"

    @BeforeEach
    fun startBot() {
        user = createUser("alice")
        create("Alice_1").andExpect { status { isCreated() } }
        bot = instances.findByUserIdOrderByCreatedAt(user.id).single()
        post("/instances/${bot.id}/start", user)
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }
        bot = reload(bot)
        api = HttpServer.create(InetSocketAddress(InetAddress.ofLiteral("127.0.0.1"), bot.port!!), 0).apply {
            createContext("/Api") { exchange ->
                exchange.use {
                    val isAllowed = it.requestHeaders.getFirst("Authentication") == keys.keyFor(bot.id)
                    val answer = answer(it.requestURI.path, it.requestBody.readAllBytes().decodeToString())
                    it.sendResponseHeaders(if (isAllowed) 200 else 401, answer.size.toLong())
                    it.responseBody.write(answer)
                }
            }
            start()
        }
    }

    @AfterEach
    fun stopApi() = api.stop(0)

    private fun create(login: String) =
        post("/instances", user, """{"miner_type": "SteamCardFarmer", "steam_login": "$login"}""")

    private fun answer(path: String, body: String): ByteArray {
        if (body.isNotEmpty() || path != BOT) requests += "$path $body".trim()
        val ids = Regex("""\d+""").findAll(body).map { it.value.toLong() }.toSet()
        val result = when {
            path == BOT -> """{"steam": {"CardsFarmer": {"CurrentGamesFarming": [${games.substringBefore(",{")}],
                "GamesToFarm": [$games], "TimeRemaining": "1.02:30:00.5", "Paused": false}, $state}}"""

            "fbadd" in body -> "\"Done!\"".also { skipped += ids }

            "fbrm" in body -> "\"Done!\"".also { skipped -= ids }

            "addlicense" in body -> "\"<steam> ID: sub/${ids.single()} | Status: $license\""

            path.endsWith("/Command") -> "\"<steam> ${skipped.joinToString().ifEmpty { "Empty!" }}\""

            else -> "null"
        }
        if (path.endsWith("/Start")) state = SCANNING
        return """{"Result": $result, "Message": "OK", "Success": true}""".toByteArray()
    }

    private fun game(id: Int, name: String, cards: Int) =
        """{"AppID": $id, "GameName": "$name", "CardsRemaining": $cards, "HoursPlayed": 3.2}"""

    private fun searches() = requests.count { "farm steam" in it }

    private fun configFile(name: String) = properties.instancesDir.resolve(bot.id).resolve(name).readText()

    @Test
    fun `logs in with the app of the owner`() {
        state = LOGGED_OUT.replace("8", "0")
        monitor.check()
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.steam_state") { value(null) } } // Just started.
        state = LOGGED_OUT
        monitor.check()
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.steam_state.signed_in") { value(false) }
            jsonPath("$.steam_state.qr_url") { value(null) }
            jsonPath("$.has_web_ui") { value(false) }
        }
        post("/instances/${bot.id}/steam/login", user).andExpect {
            status { isOk() }
            jsonPath("$.steam_state.qr_url") { value("https://s.team/q/1/2") }
        }
        assertEquals(listOf("$BOT/Input {\"Type\":8,\"Value\":\"Y\"}", "$BOT/Start"), requests)
        post("/instances/${bot.id}/steam/login", user).andExpect { status { isOk() } }
        assertEquals(2, requests.size, "Asking for a fresh code must not start another login")
        post("/instances/${bot.id}/steam/login", createUser("eve")).andExpect { status { isNotFound() } }

        state = LOGGED_IN
        monitor.check()
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.steam_state.signed_in") { value(true) } }
    }

    @Test
    fun `does not trust links to other sites`() {
        state = SCANNING.replace("s.team", "s.team.example.org")
        monitor.check()
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.steam_state") { value(null) } }
    }

    @Test
    fun `counts collected cards and shows the progress`() {
        state = LOGGED_IN
        games = "${game(440, "Fortress", 3)},${game(730, "Strike", 2)}"
        monitor.check()
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.steam_state.farming[0]") { value("Fortress") }
            jsonPath("$.steam_state.cards_left") { value(5) }
            jsonPath("$.steam_state.hours_left") { value(27) }
            jsonPath("$.steam_state.account_in_use") { value(false) }
        }
        games = game(730, "Strike", 1)
        monitor.check()
        get("/instances/${bot.id}/steam/games", user).andExpect {
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].name") { value("Fortress") }
            jsonPath("$[0].cards_left") { value(3) } // Only gone from the list, not finished.
            jsonPath("$[1].cards_collected") { value(1) }
        }
        docker.output[bot.containerName] = listOf(
            "2026-12-30 01:11:15|dotnet-19|INFO|steam|ShouldFarm() Farming status for 440 (Fortress): 0 cards remaining",
            "2026-12-30 01:11:15|dotnet-19|INFO|steam|ShouldFarm() Farming status for 730 (Strike): 0 cards remaining",
        )
        repeat(2) { monitor.check() }
        get("/instances/${bot.id}/steam/games", user).andExpect {
            jsonPath("$[0].cards_left") { value(0) }
            jsonPath("$[0].cards_collected") { value(3) }
            jsonPath("$[1].cards_left") { value(1) }
        }
        get("/instances/${bot.id}/steam/games", createUser("eve")).andExpect { status { isNotFound() } }
    }

    @Test
    fun `collects cards of the chosen games without a restart`() {
        state = LOGGED_IN
        games = "${game(440, "Fortress", 3)},${game(730, "Strike", 2)}"
        monitor.check()
        assertTrue(skipped.isEmpty())
        patch("/instances/${bot.id}", user, """{"games": ["440"]}""").andExpect {
            jsonPath("$.restart_required") { value(false) }
        }
        monitor.check()
        assertEquals(setOf(730L), skipped)
        assertEquals(0, searches())
        repeat(2) { monitor.check() }
        assertEquals(1, searches(), "One search is enough for a change")
        patch("/instances/${bot.id}", user, """{"skip_games": true}""")
        monitor.check()
        assertEquals(setOf(440L), skipped)
        repeat(2) { monitor.check() }
        assertEquals(2, searches())
        patch("/instances/${bot.id}", user, """{"games": ["Rust"]}""").andExpect { status { isBadRequest() } }
        patch("/instances/${bot.id}", user, """{"drops_only": true}""").andExpect { status { isBadRequest() } }
    }

    @Test
    fun `adds free games to the library only if the owner wants it`() {
        `when`(offers.free()).thenReturn(
            listOf(SteamOffer(11, 1, "Racer", isExtra = false), SteamOffer(22, 2, "Hats", isExtra = true)),
        )
        state = LOGGED_IN
        monitor.check()
        assertEquals(0, licenses())

        patch("/instances/${bot.id}", user, """{"steam_settings": ${settings("\"claim_games\": true")}}""").andExpect {
            jsonPath("$.restart_required") { value(false) }
        }
        repeat(2) { monitor.check() }
        assertEquals(1, licenses())
        get("/instances/${bot.id}/games", user).andExpect {
            jsonPath("$.games.length()") { value(1) }
            jsonPath("$.games[0].title") { value("Racer") }
            jsonPath("$.games[0].state") { value("claimed") }
        }
        get("/leaderboard", user).andExpect { jsonPath("$[0].total.games") { value(1) } }

        license = "Fail/DoesNotOwnRequiredApp"
        patch("/instances/${bot.id}", user, """{"steam_settings": ${settings("\"claim_extras\": true")}}""")
        repeat(2) { monitor.check() }
        assertEquals(2, licenses(), "It must not ask again at once")
        get("/instances/${bot.id}/games", user).andExpect { jsonPath("$.games[0].state") { value("open") } }

        // The answer to the last try came too late, so the game is there by now.
        license = "Fail/AlreadyPurchased"
        jdbc.sql("UPDATE steam_claims SET tried_at = TIMESTAMP WITH TIME ZONE '2026-01-01 00:00:00+00'").update()
        monitor.check()
        assertEquals(3, licenses())
        get("/leaderboard", user).andExpect { status { isOk() } }
        get("/instances/${bot.id}/games", user).andExpect { jsonPath("$.games[0].state") { value("claimed") } }
    }

    private fun licenses() = requests.count { "addlicense" in it }

    private fun settings(more: String) = """{"farming_order": "most_cards", "skip_refundable": true, $more}"""

    @Test
    fun `pauses for its owner`() {
        state = LOGGED_IN
        post("/instances/${bot.id}/steam/pause", user).andExpect { status { isOk() } }
        post("/instances/${bot.id}/steam/resume", user).andExpect { status { isOk() } }
        assertEquals(listOf("$BOT/Pause {\"Permanent\":true}", "$BOT/Resume"), requests)
    }

    @Test
    fun `keeps to itself on Steam and applies the settings`() {
        val account = configFile("account.json")
        listOf(
            "\"SteamLogin\":\"alice_1\"",
            "\"OnlineStatus\":0",
            "\"FarmingPreferences\":16",
            "\"RemoteCommunication\":0",
        ).forEach { assertContains(account, it) }
        assertFalse("Password\":\"" in account)
        assertContains(configFile("general.json"), "\"Headless\":false")
        val loginKey = steamBot.prepare(bot).environment.getValue("ASF_CRYPTKEY")
        assertFalse(loginKey in configFile("general.json"), "The key must not be next to the login that it encrypts")

        val settings = """{"farming_order": "fewest_cards", "skip_refundable": false, "skip_unplayed": true,
            "show_online": true, "cards_at_once": true, "status_text": "Holt Karten"}"""
        patch("/instances/${bot.id}", user, """{"steam_settings": $settings}""").andExpect {
            jsonPath("$.restart_required") { value(true) }
            jsonPath("$.steam_settings.farming_order") { value("fewest_cards") }
        }
        val started = reload(bot).lastStartedAt!!
        post("/instances/${bot.id}/restart", user)
        eventually {
            assertEquals(InstanceStatus.RUNNING, reload(bot).status)
            assertTrue(reload(bot).lastStartedAt!! > started)
        }
        val changed = configFile("account.json")
        patch("/instances/${bot.id}", user, """{"steam_settings": ${settings("\"status_text\": \"{0}\"")}}""")
            .andExpect { status { isBadRequest() } }
        assertContains(changed, "\"CustomGamePlayedWhileFarming\":\"Holt Karten\"")
        listOf("\"OnlineStatus\":1", "\"FarmingPreferences\":32", "\"FarmingOrders\":[3]", "\"HoursUntilCardDrops\":0")
            .forEach { assertContains(changed, it) }
    }

    @Test
    fun `allows only one bot for each account`() {
        create("ALICE_1").andExpect { status { isConflict() } }
        create("a b").andExpect { status { isBadRequest() } }
        post("/instances", user, """{"miner_type": "SteamCardFarmer"}""").andExpect { status { isBadRequest() } }
    }

    private companion object {
        const val BOT = "/Api/Bot/steam"
        const val LOGGED_OUT = """"IsConnectedAndLoggedOn": false, "KeepRunning": false, "RequiredInput": 8"""
        const val SCANNING = """"IsConnectedAndLoggedOn": false, "KeepRunning": true, "RequiredInput": 8,
            "QrChallengeURL": "https://s.team/q/1/2""""
        const val LOGGED_IN = """"IsConnectedAndLoggedOn": true, "KeepRunning": true, "RequiredInput": 0,
            "IsPlayingPossible": true"""
    }
}
