package io.github.cptobvs.lootpanel.twitch

import com.sun.net.httpserver.HttpServer
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.coin.CoinEarnings
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.instance.DropsLogins
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
import io.github.cptobvs.lootpanel.notification.Notification
import io.github.cptobvs.lootpanel.notification.StoreNeedsUser
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.proxy.BotUiClient
import io.github.cptobvs.lootpanel.user.User
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationEventPublisher
import tools.jackson.databind.json.JsonMapper
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DropsLoginTest : IntegrationTest() {
    @Autowired private lateinit var http: BotUiClient

    @Autowired private lateinit var json: JsonMapper

    @Autowired private lateinit var logins: DropsLogins

    @Autowired private lateinit var bots: Bots

    @Autowired private lateinit var updates: InstanceUpdates

    @Autowired private lateinit var earnings: CoinEarnings

    @Autowired private lateinit var coins: Coins

    private lateinit var user: User
    private lateinit var bot: Instance
    private lateinit var api: HttpServer
    private lateinit var watcher: DropsLoginWatcher

    @Volatile private var status = 200

    @Volatile private var login = SIGNED_OUT

    private val news = mutableListOf<Notification>()
    private var now = Instant.now()
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId) = this

        override fun instant() = now
    }

    @BeforeEach
    fun startBot() {
        user = createUser("alice")
        post("/instances", user, """{"miner_type": "TwitchDropsMiner"}""").andExpect { status { isCreated() } }
        bot = instances.findByUserIdOrderByCreatedAt(user.id).single()
        post("/instances/${bot.id}/start", user)
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }
        bot = reload(bot)
        api = HttpServer.create(InetSocketAddress(InetAddress.ofLiteral("127.0.0.1"), bot.port!!), 0).apply {
            createContext("/api/status") { exchange ->
                exchange.use {
                    val answer = """{"status": "Idle", "login": $login}""".toByteArray()
                    it.sendResponseHeaders(status, answer.size.toLong())
                    it.responseBody.write(answer)
                }
            }
            start()
        }
        val events = ApplicationEventPublisher { news += (it as UserNotification).notification }
        watcher = DropsLoginWatcher(http, json, logins, bots, updates, events, clock)
    }

    @AfterEach
    fun stopApi() = api.stop(0)

    private fun checkAfter(minutes: Long, needsLogin: Boolean) {
        now += Duration.ofMinutes(minutes)
        watcher.check(bot)
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.needs_login") { value(needsLogin) } }
    }

    private fun paid(): Long {
        val before = coins.balance(user.id)
        earnings.payHour()
        return coins.balance(user.id) - before
    }

    @Test
    fun `tells once when the login has been missing for some minutes`() {
        checkAfter(0, needsLogin = false)
        checkAfter(2, needsLogin = false)
        assertEquals(1, paid())
        checkAfter(2, needsLogin = true)
        assertIs<StoreNeedsUser>(news.single())
        assertEquals(0, paid())

        login = SIGNED_IN
        checkAfter(1, needsLogin = false)
        login = SIGNED_OUT
        checkAfter(1, needsLogin = false)
        checkAfter(4, needsLogin = true)
        assertEquals(1, news.size)
    }

    @Test
    fun `does not guess when the miner does not tell`() {
        for (unclear in listOf("null", """{"status": "Login required", "user_id": null}""")) {
            login = unclear
            repeat(2) { checkAfter(5, needsLogin = false) }
        }
        login = SIGNED_OUT
        status = 401
        repeat(2) { checkAfter(5, needsLogin = false) }
        assertEquals(emptyList(), news)
    }

    private companion object {
        /** As version 2.9.1 answers. */
        const val SIGNED_OUT = """{"status": "Login required", "user_id": null, "import_pending": true}"""
        const val SIGNED_IN = """{"status": "Logged in", "user_id": 12345}"""
    }
}
