package io.github.cptobvs.lootpanel.epic

import com.jayway.jsonpath.JsonPath
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.notification.EpicLoginNeeded
import io.github.cptobvs.lootpanel.notification.EpicNeedsUser
import io.github.cptobvs.lootpanel.notification.GamesClaimed
import io.github.cptobvs.lootpanel.notification.Notification
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.results.GameState
import io.github.cptobvs.lootpanel.user.User
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationEventPublisher
import org.springframework.core.task.AsyncTaskExecutor
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.mock.http.client.MockClientHttpRequest
import org.springframework.mock.http.client.MockClientHttpResponse
import org.springframework.test.web.client.ExpectedCount.manyTimes
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.anything
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** With a pretended Epic behind the real client. */
class EpicAccountTest : IntegrationTest() {
    @Autowired private lateinit var accounts: EpicRepository

    @Autowired private lateinit var cipher: EpicSessionCipher

    @Autowired private lateinit var json: JsonMapper

    @Autowired private lateinit var transactions: TransactionTemplate

    @Autowired private lateinit var applicationTaskExecutor: AsyncTaskExecutor

    private class TestClock(var now: Instant) : Clock() {
        override fun instant() = now

        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId) = this
    }

    private val clock = TestClock(Instant.parse("2026-01-10T12:00:00Z"))
    private val news = mutableListOf<Notification>()
    private val requests = mutableListOf<String>()
    private var library = ""
    private var price = 0
    private var purchase = """{"quickPurchaseStatus": "SUCCESS"}"""
    private var grantsGame = true
    private val failures = mutableMapOf<String, Pair<HttpStatus, String>>()
    private var nonce: String? = null
    private var logins = 0

    private lateinit var user: User
    private lateinit var claimer: EpicClaimer
    private lateinit var service: EpicAccountServiceImpl

    private fun answer(request: MockClientHttpRequest): Pair<HttpStatus, String> {
        val path = request.uri.path
        requests += "${request.method} ${path.substringAfterLast('/')} ${request.bodyAsString}"
        failures.entries.find { it.key in path }?.let { return it.value }
        val body = when {
            path.endsWith("/freeGamesPromotions") -> {
                """{"data": {"Catalog": {"searchStore": {"elements": [
                {"title": "Star Ferry", "id": "o1", "namespace": "n1", "promotions": {"promotionalOffers": [
                {"promotionalOffers": [{"startDate": "2026-01-08T16:00:00Z", "endDate": "2026-01-15T16:00:00Z",
                "discountSetting": {"discountPercentage": 0}}]}]}}]}}}}"""
            }

            path.endsWith("/token") -> {
                """{"access_token": "secret-access-${++logins}",
                "refresh_token": "secret-refresh", "expires_in": 7200, "account_id": "e1"}"""
            }

            path.endsWith("/exchange") -> {
                """{"code": "x1"}"""
            }

            path.endsWith("/account/e1") -> {
                """{"displayName": "Alice", "country": "DE", "email": "a@epic.test"}"""
            }

            path.endsWith("/graphql") -> {
                """{"data": {"Catalog": {"catalogOffer": {"items": [
                {"id": "i1", "namespace": "n1"}], "price": {"totalPrice": {"originalPrice": 2499,
                "discountPrice": $price}}}}}}"""
            }

            path.endsWith("/entitlements") -> {
                "[$library]"
            }

            path.endsWith("/quickPurchase") -> {
                purchase.also { if (grantsGame) library = OWNED }
            }

            else -> {
                "{}"
            }
        }
        return HttpStatus.OK to body
    }

    @BeforeEach
    fun setUpEpic() {
        user = createUser("alice")
        val builder = RestClient.builder()
        MockRestServiceServer.bindTo(builder).build().expect(manyTimes(), anything()).andRespond { request ->
            val (status, body) = answer(request as MockClientHttpRequest)
            MockClientHttpResponse(body.toByteArray(), status).apply {
                headers.contentType = MediaType.APPLICATION_JSON
                nonce?.takeIf { status.isError }?.let { headers.add("DPoP-Nonce", it) }
            }
        }
        val client = EpicClient(json, clock, builder.clone())
        val events = ApplicationEventPublisher { news += (it as UserNotification).notification }
        claimer =
            EpicClaimer(
                EpicOffers(clock, builder.clone()),
                client,
                accounts,
                cipher,
                events,
                applicationTaskExecutor,
                clock,
            )
        service =
            EpicAccountServiceImpl(accounts, client, claimer, cipher, transactions, applicationTaskExecutor, clock)
    }

    private fun logIn(userId: String = user.id) {
        val url = service.startLogin(userId).url
        val state = Regex("state=([^&]+)").find(url)!!.groupValues[1]
        service.finishLogin(userId, "${EpicClient.REDIRECT}?code=c1&state=$state")
        // The check after the login runs in the background, and only one at a time.
        claimer.check(userId)
    }

    private fun claim() = accounts.findClaims(user.id).single()

    private fun count(path: String) = requests.count { path in it }

    @Test
    fun `claims a free game after the login`() {
        logIn()
        assertEquals(GameState.CLAIMED, claim().state)
        assertEquals(listOf<Notification>(GamesClaimed(listOf("Star Ferry"))), news)
        val account = service.account(user.id)
        assertEquals("Alice", account.name)
        assertTrue(account.signedIn)
        // Neither the tokens nor the address are readable in the database.
        val stored = jdbc.sql("SELECT * FROM epic_accounts").query().listOfRows().toString()
        assertFalse("secret" in stored || "epic.test" in stored)
        claimer.check(user.id)
        assertEquals(1, count("quickPurchase"))
    }

    @Test
    fun `knows what the user already has`() {
        library = OWNED
        logIn()
        assertEquals(GameState.OWNED, claim().state)
        assertEquals(0, count("quickPurchase"))
        assertEquals(emptyList(), news)
    }

    @Test
    fun `never buys anything`() {
        price = 499
        logIn()
        assertEquals("not free", claim().detail)
        assertEquals(0, count("quickPurchase"))
    }

    @Test
    fun `leaves captchas to the user and notices when they are done`() {
        purchase = """{"quickPurchaseStatus": "CAPTCHA_VERIFY_FAILED"}"""
        grantsGame = false
        logIn()
        assertEquals("challenge", claim().detail)
        val tries = count("quickPurchase")
        clock.now += Duration.ofHours(7)
        claimer.check(user.id)
        assertEquals(tries, count("quickPurchase"))
        assertEquals(listOf<Notification>(EpicNeedsUser("Star Ferry")), news)
        library = OWNED
        clock.now += Duration.ofHours(7)
        claimer.check(user.id)
        assertEquals(GameState.CLAIMED, claim().state)
        assertEquals(GamesClaimed(listOf("Star Ferry")), news.last())
    }

    @Test
    fun `leaves it to the user when Epic refuses`() {
        failures["quickPurchase"] = HttpStatus.FORBIDDEN to "{}"
        logIn()
        assertEquals("blocked", claim().detail)
        assertEquals(listOf<Notification>(EpicNeedsUser("Star Ferry")), news)
        val tries = count("quickPurchase")
        clock.now += Duration.ofHours(7)
        claimer.check(user.id)
        assertEquals(tries, count("quickPurchase"))
    }

    @Test
    fun `renews the login even if Epic does not tell what is free`() {
        logIn()
        val before = accounts.find(user.id)!!.session
        failures["freeGamesPromotions"] = HttpStatus.BAD_GATEWAY to ""
        clock.now += Duration.ofHours(1)
        claimer.check(user.id)
        assertTrue(accounts.find(user.id)!!.session != before)
    }

    @Test
    fun `limits how often a user can ask`() {
        repeat(3) { post("/epic/account/check", user).andExpect { status { isAccepted() } } }
        post("/epic/account/check", user).andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `finds a game whose answer got lost`() {
        failures["quickPurchase"] = HttpStatus.BAD_GATEWAY to ""
        logIn()
        assertEquals("no answer", claim().detail)
        library = OWNED
        clock.now += Duration.ofHours(2)
        claimer.check(user.id)
        assertEquals(GameState.CLAIMED, claim().state)
    }

    @Test
    fun `keeps the login alive and asks for a new one when it has ended`() {
        logIn()
        val before = accounts.find(user.id)!!
        clock.now += Duration.ofHours(1)
        claimer.check(user.id)
        val renewed = accounts.find(user.id)!!
        assertTrue(renewed.session != before.session && renewed.renewAt > before.renewAt)

        // A failure on the way is no reason to log in again.
        clock.now += Duration.ofHours(1)
        failures["/token"] = HttpStatus.BAD_GATEWAY to "<html>"
        claimer.check(user.id)
        assertEquals(renewed.session, accounts.find(user.id)!!.session)

        failures["/token"] = HttpStatus.BAD_REQUEST to """{"errorCode": "errors.epic.invalid_refresh_token"}"""
        claimer.check(user.id)
        assertNull(accounts.find(user.id)!!.session)
        assertEquals(EpicLoginNeeded, news.last())
        assertEquals(emptyList(), accounts.findActive())
    }

    @Test
    fun `waits when Epic wants fewer requests`() {
        failures["entitlements"] = HttpStatus.TOO_MANY_REQUESTS to "{}"
        logIn()
        val asked = requests.size
        claimer.check(user.id)
        assertEquals(asked, requests.size)
        failures.clear()
        clock.now += Duration.ofMinutes(61)
        claimer.check(user.id)
        assertEquals(GameState.CLAIMED, claim().state)
    }

    @Test
    fun `answers with the nonce that Epic wants`() {
        nonce = "abc"
        failures["/token"] = HttpStatus.BAD_REQUEST to """{"errorCode": "use_dpop_nonce"}"""
        assertTrue(runCatching { logIn() }.isFailure)
        assertEquals(2, count(" token "))
    }

    @Test
    fun `an Epic account belongs to one user`() {
        logIn()
        val bob = createUser("bob")
        val error = runCatching { logIn(bob.id) }.exceptionOrNull()
        assertContains(error?.message.orEmpty(), "Somebody else")
        service.disconnect(user.id)
        assertNull(service.account(user.id).name)
        logIn(bob.id)
        assertEquals("Alice", service.account(bob.id).name)
    }

    @Test
    fun `only accepts the address of the own login`() {
        put("/epic/account/login", user, """{"address": "x"}""").andExpect { status { isConflict() } }
        val url: String = JsonPath.read(
            post("/epic/account/login", user).andReturn().response.contentAsString,
            "$.url",
        )
        assertContains(url, "redirect_uri=http%3A%2F%2F127.0.0.1%3A34112%2Flauncher%2Fauthorized")
        val state = Regex("state=([^&]+)").find(url)!!.groupValues[1]
        listOf(
            "nonsense",
            "http://127.0.0.1:34112/launcher/authorized?code=c&state=other",
            "https://evil.test/launcher/authorized?code=c&state=$state",
            "${EpicClient.REDIRECT}?state=$state",
        ).forEach {
            put("/epic/account/login", user, """{"address": "$it"}""").andExpect { status { isBadRequest() } }
        }
        get("/epic/account", user).andExpect {
            jsonPath("$.signed_in") { value(false) }
            jsonPath("$.games.length()") { value(0) }
        }
        get("/epic/account", null).andExpect { status { isUnauthorized() } }
    }

    private companion object {
        const val OWNED = """{"namespace": "n1", "catalogItemId": "i1", "status": "ACTIVE"}"""
    }
}
