package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.epic.EpicClient
import io.github.cptobvs.lootpanel.epic.EpicOffers
import io.github.cptobvs.lootpanel.epic.EpicStore
import io.github.cptobvs.lootpanel.gog.GogClient
import io.github.cptobvs.lootpanel.gog.GogStore
import io.github.cptobvs.lootpanel.notification.ClaimItYourself
import io.github.cptobvs.lootpanel.notification.GamesClaimed
import io.github.cptobvs.lootpanel.notification.Notification
import io.github.cptobvs.lootpanel.notification.StoreLoginNeeded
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
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** With pretended stores behind the real clients. */
class StoreClaimerTest : IntegrationTest() {
    @Autowired private lateinit var accounts: StoreRepository

    @Autowired private lateinit var cipher: SessionCipher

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
    private var isConfirmed = true
    private var logins = 0
    private var editionOf = listOf("i1")
    private var isClaimedAtGog = false
    private var gogClaim = "{}"
    private var gogRefresh = "refresh"
    private var gogRefuses = emptySet<String>()
    private var gogStatus = HttpStatus.UNAUTHORIZED
    private var gogRefusal = "<html>"

    private lateinit var user: User
    private lateinit var claimer: StoreClaimer
    private lateinit var service: StoreServiceImpl
    private lateinit var epic: OwnStore
    private lateinit var gog: OwnStore

    private fun answer(request: MockClientHttpRequest): Pair<HttpStatus, String> {
        val path = request.uri.path
        if (request.uri.host.endsWith("gog.com")) return answerOfGog(request)
        requests += "${request.method} ${path.substringAfterLast('/')} ${request.bodyAsString}"
        failures.entries.find { it.key in path }?.let { return it.value }
        val body = when {
            path.endsWith("/freeGamesPromotions") -> {
                """{"data": {"Catalog": {"searchStore": {"elements": [
                {"title": "Star Ferry", "id": "o1", "namespace": "n1", "promotions": {"promotionalOffers": [
                {"promotionalOffers": [{"startDate": "2026-01-08T16:00:00Z", "endDate": "2026-01-15T16:00:00Z",
                "discountSetting": {"discountPercentage": 0}}]}]}}]}}}}"""
            }

            path.endsWith("/deviceAuthorization") -> {
                """{"verification_uri_complete": "https://epic.test/activate?userCode=AB", "device_code": "d1"}"""
            }

            path.endsWith("/token") -> {
                if ("device_code" in request.bodyAsString && !isConfirmed) return HttpStatus.BAD_REQUEST to PENDING
                """{"access_token": "secret-access-${++logins}",
                "refresh_token": "secret-refresh", "expires_in": 7200, "account_id": "e1"}"""
            }

            path.endsWith("/home") -> {
                MOBILE_ANSWER.takeIf { "android" in request.uri.query } ?: """{"data": []}"""
            }

            path.endsWith("/exchange") -> {
                """{"code": "x1"}"""
            }

            path.endsWith("/account/e1") -> {
                """{"displayName": "Alice", "country": "DE", "email": "a@epic.test"}"""
            }

            path.endsWith("/graphql") -> {
                val items = editionOf.joinToString { """{"id": "$it", "namespace": "n1"}""" }
                if ("searchStore" in request.bodyAsString) return HttpStatus.OK to SEARCH_ANSWER
                """{"data": {"Catalog": {"catalogOffer": {"items": [$items], "price": {"totalPrice": {"originalPrice": 2499,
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

    private fun answerOfGog(request: MockClientHttpRequest): Pair<HttpStatus, String> {
        val path = request.uri.path
        requests += "GOG ${request.method} ${request.uri.host}$path"
        val isPlain = request.headers.getFirst("Authorization") == null
        return HttpStatus.OK to when {
            path.endsWith("/token") -> {
                if ("dead" in request.uri.query) return HttpStatus.BAD_REQUEST to gogRefusal
                """{"access_token": "secret-gog", "refresh_token": "secret-$gogRefresh", "expires_in": 3600}"""
            }

            path.endsWith("/userData.json") -> {
                """{"isLoggedIn": true, "userId": "g1", "username": "alice_gog"}"""
            }

            path.endsWith("/2f") -> {
                """{"sections": [{"sectionId": "s1", "sectionType": "GIVEAWAY_SECTION"}]}"""
            }

            path.endsWith("/s1") -> {
                """{"properties": {"endDate": "2026-01-12T16:00:59.000+02:00",
                "product": {"id": "77", "title": "Pond Pirates"}}}"""
            }

            isPlain || request.uri.host in gogRefuses -> {
                return gogStatus to "{}"
            }

            path.endsWith("/status") -> {
                """{"isClaimed": $isClaimedAtGog}"""
            }

            path.endsWith("/games") -> {
                """{"owned": [12, 13]}"""
            }

            else -> {
                gogClaim.also { isClaimedAtGog = true }
            }
        }
    }

    private fun logInToGog() {
        service.startLogin(user.id, "gog")
        service.finishLogin(user.id, "gog", "https://embed.gog.com/on_login_success?origin=client&code=c1")
        claimer.check(gog, user.id)
    }

    private fun claimAtGog() = accounts.findClaims(user.id, GameStore.GOG).single()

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
        val events = ApplicationEventPublisher { news += (it as UserNotification).notification }
        epic = EpicStore(EpicOffers(clock, builder.clone()), EpicClient(json, clock, builder.clone()), json)
        gog = GogStore(GogClient(builder.clone()), json, clock)
        val stores = listOf(epic, gog)
        claimer = StoreClaimer(stores, accounts, cipher, events, applicationTaskExecutor, clock)
        service =
            StoreServiceImpl(stores, accounts, claimer, cipher, transactions, applicationTaskExecutor, clock)
    }

    private fun account(userId: String = user.id, store: GameStore = GameStore.EPIC) =
        service.all(userId).single { it.store == store }.account

    private fun logIn(userId: String = user.id) {
        service.startLogin(userId, "epic")
        assertTrue(service.checkLogin(userId, "epic").connected)
        // The check after the login runs in the background, and only one at a time.
        claimer.check(epic, userId)
    }

    /** Returns the state of a login whose address the user has to bring back. */
    private fun startWithoutCode(): String {
        failures["deviceAuthorization"] = HttpStatus.FORBIDDEN to "{}"
        val login = service.startLogin(user.id, "epic")
        assertEquals(EpicClient.REDIRECT, login.redirect)
        assertContains(login.url, "redirect_uri=http%3A%2F%2F127.0.0.1%3A34112%2Flauncher%2Fauthorized")
        return Regex("state=([^&]+)").find(login.url)!!.groupValues[1]
    }

    private fun claim() = accounts.findClaims(user.id, GameStore.EPIC).single()

    private fun count(path: String) = requests.count { path in it }

    @Test
    fun `claims a free game after the login`() {
        logIn()
        assertEquals(GameState.CLAIMED, claim().state)
        assertEquals(listOf<Notification>(GamesClaimed(listOf("Star Ferry"))), news)
        val account = account()!!
        assertEquals("Alice", account.name)
        assertTrue(account.signedIn)
        // Neither the tokens nor the address are readable in the database.
        val stored = jdbc.sql("SELECT * FROM store_accounts").query().listOfRows().toString()
        assertFalse("secret" in stored || "epic.test" in stored)
        claimer.check(epic, user.id)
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
        claimer.check(epic, user.id)
        assertEquals(tries, count("quickPurchase"))
        assertEquals(listOf<Notification>(ClaimItYourself("Star Ferry", "Epic")), news)
        library = OWNED
        clock.now += Duration.ofHours(7)
        claimer.check(epic, user.id)
        assertEquals(GameState.CLAIMED, claim().state)
        assertEquals(GamesClaimed(listOf("Star Ferry")), news.last())
    }

    @Test
    fun `leaves it to the user when Epic refuses`() {
        failures["quickPurchase"] = HttpStatus.FORBIDDEN to "{}"
        logIn()
        assertEquals("blocked", claim().detail)
        assertEquals(listOf<Notification>(ClaimItYourself("Star Ferry", "Epic")), news)
        val tries = count("quickPurchase")
        clock.now += Duration.ofHours(7)
        claimer.check(epic, user.id)
        assertEquals(tries, count("quickPurchase"))
    }

    @Test
    fun `renews the login even if Epic does not tell what is free`() {
        logIn()
        val before = accounts.find(user.id, GameStore.EPIC)!!.session
        failures["freeGamesPromotions"] = HttpStatus.BAD_GATEWAY to ""
        clock.now += Duration.ofHours(1)
        claimer.check(epic, user.id)
        assertTrue(accounts.find(user.id, GameStore.EPIC)!!.session != before)
    }

    @Test
    fun `limits how often a user can ask`() {
        repeat(3) { post("/stores/epic/check", user).andExpect { status { isAccepted() } } }
        post("/stores/epic/check", user).andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `finds a game whose answer got lost`() {
        failures["quickPurchase"] = HttpStatus.BAD_GATEWAY to ""
        logIn()
        assertEquals("no answer", claim().detail)
        library = OWNED
        clock.now += Duration.ofHours(2)
        claimer.check(epic, user.id)
        assertEquals(GameState.CLAIMED, claim().state)
    }

    @Test
    fun `keeps the login alive and asks for a new one when it has ended`() {
        logIn()
        val before = accounts.find(user.id, GameStore.EPIC)!!
        clock.now += Duration.ofHours(1)
        claimer.check(epic, user.id)
        val renewed = accounts.find(user.id, GameStore.EPIC)!!
        assertTrue(renewed.session != before.session && renewed.renewAt > before.renewAt)

        // A failure on the way is no reason to log in again.
        clock.now += Duration.ofHours(1)
        failures["/token"] = HttpStatus.BAD_GATEWAY to "<html>"
        claimer.check(epic, user.id)
        assertEquals(renewed.session, accounts.find(user.id, GameStore.EPIC)!!.session)

        failures["/token"] = HttpStatus.BAD_REQUEST to """{"errorCode": "errors.epic.invalid_refresh_token"}"""
        claimer.check(epic, user.id)
        assertNull(accounts.find(user.id, GameStore.EPIC)!!.session)
        assertEquals(StoreLoginNeeded("Epic"), news.last())
        assertEquals(emptyList(), accounts.findActive())
    }

    @Test
    fun `waits when Epic wants fewer requests`() {
        failures["entitlements"] = HttpStatus.TOO_MANY_REQUESTS to "{}"
        logIn()
        val asked = requests.size
        claimer.check(epic, user.id)
        assertEquals(asked, requests.size)
        failures.clear()
        clock.now += Duration.ofMinutes(61)
        claimer.check(epic, user.id)
        assertEquals(GameState.CLAIMED, claim().state)
    }

    @Test
    fun `answers with the nonce that Epic wants`() {
        val state = startWithoutCode()
        nonce = "abc"
        failures["/token"] = HttpStatus.BAD_REQUEST to """{"errorCode": "use_dpop_nonce"}"""
        assertTrue(
            runCatching {
                service.finishLogin(user.id, "epic", "${EpicClient.REDIRECT}?code=c1&state=$state")
            }.isFailure,
        )
        assertEquals(2, count("grant_type=authorization_code"))
    }

    @Test
    fun `an Epic account belongs to one user`() {
        logIn()
        val bob = createUser("bob")
        val error = runCatching { logIn(bob.id) }.exceptionOrNull()
        assertContains(error?.message.orEmpty(), "Somebody else")
        service.disconnect(user.id, "epic")
        assertNull(account())
        logIn(bob.id)
        assertEquals("Alice", account(bob.id)?.name)
    }

    @Test
    fun `only accepts the address of the own login`() {
        put("/stores/epic/login", user, """{"address": "x"}""").andExpect { status { isConflict() } }
        post("/stores/epic/login/check", user).andExpect { status { isConflict() } }
        val state = startWithoutCode()
        listOf(
            "nonsense",
            "http://127.0.0.1:34112/launcher/authorized?code=c&state=other",
            "https://evil.test/launcher/authorized?code=c&state=$state",
            "${EpicClient.REDIRECT}?state=$state",
        ).forEach {
            assertFailsWith<BadRequestException> { service.finishLogin(user.id, "epic", it) }
        }
        service.finishLogin(user.id, "epic", "${EpicClient.REDIRECT}?code=c&state=$state")
        assertEquals("Alice", account()?.name)
        post("/stores/steam/login", user).andExpect { status { isNotFound() } }
        get("/stores", null).andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `connects once the user has confirmed`() {
        isConfirmed = false
        assertNull(service.startLogin(user.id, "epic").redirect)
        assertFalse(service.checkLogin(user.id, "epic").connected)
        isConfirmed = true
        // Epic is not asked more often than it wants.
        assertFalse(service.checkLogin(user.id, "epic").connected)
        assertEquals(1, count("grant_type=device_code"))
        clock.now += Duration.ofSeconds(10)
        failures["/exchange"] = HttpStatus.BAD_GATEWAY to ""
        assertFalse(service.checkLogin(user.id, "epic").connected)
        failures.clear()
        clock.now += Duration.ofSeconds(10)
        assertTrue(service.checkLogin(user.id, "epic").connected)
        assertEquals("Alice", account()?.name)
        // The first answer may have been lost, but Epic takes the code only once.
        assertTrue(service.checkLogin(user.id, "epic").connected)
        assertEquals(2, count("grant_type=device_code"))
    }

    @Test
    fun `starts again when the code has ended`() {
        service.startLogin(user.id, "epic")
        failures["/token"] = HttpStatus.BAD_REQUEST to """{"errorCode": "errors.com.epicgames.not_found"}"""
        assertFailsWith<BadGatewayException> { service.checkLogin(user.id, "epic") }
        assertFailsWith<ConflictException> { service.checkLogin(user.id, "epic") }
        repeat(9) { val _ = service.startLogin(user.id, "gog") }
        repeat(9) { val _ = service.startLogin(user.id, "epic") }
        assertFailsWith<TooManyRequestsException> { service.startLogin(user.id, "epic") }
    }

    @Test
    fun `claims an edition although the user has the game`() {
        editionOf = listOf("i1", "i2")
        library = OWNED
        purchase = """{"quickPurchaseStatus": "FAILED"}"""
        grantsGame = false
        logIn()
        assertEquals(1, count("quickPurchase"))
    }

    @Test
    fun `tells why Epic refuses`() {
        failures["quickPurchase"] = HttpStatus.BAD_REQUEST to
            """{"errorCode": "errors.com.epicgames.purchase.prerequisites_not_satisfied"}"""
        logIn()
        assertEquals("base game", claim().detail)
    }

    @Test
    fun `claims games for phones and discounts only for those who want them`() {
        library = OWNED
        logIn()
        assertEquals(1, accounts.findClaims(user.id, GameStore.EPIC).size)
        accounts.setOptions(user.id, GameStore.EPIC, StoreOptions(mobile = true, discounts = true))
        // They all have the same item here, so the user already has them.
        claimer.check(epic, user.id)
        val titles = accounts.findClaims(user.id, GameStore.EPIC).map(StoreClaim::title).toSet()
        assertEquals(setOf("Star Ferry", "Calm Cats (Android)", "Tiny Train"), titles)
        // They stay after another login.
        logIn()
        assertTrue(account()!!.options.mobile)
    }

    @Test
    fun `claims at GOG`() {
        logInToGog()
        assertEquals(GameState.CLAIMED, claimAtGog().state)
        assertEquals("alice_gog", account(store = GameStore.GOG)?.name)
        assertEquals(1, requests.count { "/giveaway/claim" in it })
        assertFalse("secret" in jdbc.sql("SELECT * FROM store_accounts").query().listOfRows().toString())
        claimer.check(gog, user.id)
        assertEquals(1, requests.count { "/giveaway/claim" in it })
    }

    @Test
    fun `tries the other address of GOG and then leaves it to the user`() {
        gogRefuses = setOf("www.gog.com")
        logInToGog()
        assertEquals(GameState.CLAIMED, claimAtGog().state)
        service.disconnect(user.id, "gog")
        jdbc.sql("DELETE FROM store_claims").update()
        isClaimedAtGog = false
        gogRefuses = setOf("www.gog.com", "embed.gog.com")
        logInToGog()
        assertEquals("blocked", claimAtGog().detail)
        assertEquals(ClaimItYourself("Pond Pirates", "GOG"), news.last())
    }

    @Test
    fun `knows when GOG ends a login`() {
        gogRefresh = "dead"
        logInToGog()
        clock.now += Duration.ofHours(1)
        // Whatever stands in front of GOG cannot end it.
        claimer.check(gog, user.id)
        assertTrue(account(store = GameStore.GOG)!!.signedIn)
        gogRefusal = """{"error": "invalid_grant"}"""
        claimer.check(gog, user.id)
        assertEquals(StoreLoginNeeded("GOG"), news.last())
    }

    @Test
    fun `leaves it to the user when GOG forbids everything`() {
        gogRefuses = setOf("www.gog.com", "embed.gog.com")
        gogStatus = HttpStatus.FORBIDDEN
        logInToGog()
        assertEquals("blocked", claimAtGog().detail)
        assertEquals(listOf<Notification>(ClaimItYourself("Pond Pirates", "GOG")), news)
    }

    @Test
    fun `does not take credit for games after a failed look`() {
        library = OWNED
        failures["entitlements"] = HttpStatus.BAD_GATEWAY to ""
        logIn()
        assertEquals(emptyList(), accounts.findClaims(user.id, GameStore.EPIC))
        failures.clear()
        claimer.check(epic, user.id)
        assertEquals(GameState.OWNED, claim().state)
        assertEquals(emptyList(), news)
    }

    @Test
    fun `keeps the reason after a failed look`() {
        purchase = """{"quickPurchaseStatus": "CAPTCHA_VERIFY_FAILED"}"""
        grantsGame = false
        logIn()
        failures["entitlements"] = HttpStatus.BAD_GATEWAY to ""
        clock.now += Duration.ofHours(7)
        claimer.check(epic, user.id)
        assertEquals("challenge", claim().detail)
    }

    @Test
    fun `asks a store without an answer only once a minute`() {
        failures["freeGamesPromotions"] = HttpStatus.BAD_GATEWAY to ""
        repeat(3) { assertNull(service.all(user.id).first { it.store == GameStore.EPIC }.offers) }
        assertEquals(1, count("freeGamesPromotions"))
        clock.now += Duration.ofMinutes(2)
        assertNull(service.all(user.id).first { it.store == GameStore.EPIC }.offers)
        assertEquals(2, count("freeGamesPromotions"))
    }

    private companion object {
        const val PENDING = """{"errorCode": "errors.com.epicgames.account.oauth.authorization_pending"}"""
        const val SEARCH_ANSWER = """{"data": {"Catalog": {"searchStore": {"elements": [
            {"title": "Tiny Train", "id": "o2", "namespace": "n1", "offerType": "BASE_GAME",
            "price": {"lineOffers": [{"appliedRules": [{"endDate": "2026-01-12T00:00:00Z"}]}]}},
            {"title": "Red Wagon", "id": "o3", "namespace": "n1", "offerType": "DLC",
            "price": {"lineOffers": [{"appliedRules": [{"endDate": "2026-01-12T00:00:00Z"}]}]}}]}}}}"""
        const val MOBILE_ANSWER = """{"data": [{"type": "other", "offers": [{"offerId": "x", "sandboxId": "x"}]},
            {"type": "freeGame", "offers": [{"offerId": "o4", "sandboxId": "n1", "content": {"title": "Calm Cats",
            "purchase": [{"purchaseType": "Claim", "discount": {"discountEndDate": "2026-01-12T00:00:00Z"}}]}}]}]}"""
        const val OWNED = """{"namespace": "n1", "catalogItemId": "i1", "status": "ACTIVE"}"""
    }
}
