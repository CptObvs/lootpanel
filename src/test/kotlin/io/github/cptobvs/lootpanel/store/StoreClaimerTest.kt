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
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.gog.GogClient
import io.github.cptobvs.lootpanel.gog.GogStore
import io.github.cptobvs.lootpanel.instance.ClaimSettings
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceLifecycle
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
import io.github.cptobvs.lootpanel.notification.ClaimItYourself
import io.github.cptobvs.lootpanel.notification.GamesClaimed
import io.github.cptobvs.lootpanel.notification.Notification
import io.github.cptobvs.lootpanel.notification.StoreLoginNeeded
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.results.GameState
import io.github.cptobvs.lootpanel.steam.SteamOffers
import io.github.cptobvs.lootpanel.steam.SteamStore
import io.github.cptobvs.lootpanel.steam.SteamStoreClient
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import io.github.cptobvs.lootpanel.user.toCurrentUser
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
import java.util.Base64
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** With pretended stores behind the real clients. */
class StoreClaimerTest : IntegrationTest() {
    @Autowired private lateinit var accounts: StoreRepository

    @Autowired private lateinit var cipher: SessionCipher

    @Autowired private lateinit var json: JsonMapper

    @Autowired private lateinit var transactions: TransactionTemplate

    @Autowired private lateinit var browserStores: BrowserStores

    @Autowired private lateinit var bots: InstanceService

    @Autowired private lateinit var lifecycle: InstanceLifecycle

    @Autowired private lateinit var updates: InstanceUpdates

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
    private lateinit var bot: Instance
    private lateinit var claimer: StoreClaimer
    private lateinit var service: StoreServiceImpl
    private lateinit var epic: OwnStore
    private lateinit var gog: OwnStore
    private lateinit var steam: OwnStore
    private var steamLibrary = ""
    private var steamResult = "1"

    private fun answer(request: MockClientHttpRequest): Pair<HttpStatus, String> {
        val path = request.uri.path
        if (request.uri.host.endsWith("gog.com")) return answerOfGog(request)
        if (request.uri.host.endsWith("steampowered.com")) return answerOfSteam(request)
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

    private fun answerOfSteam(request: MockClientHttpRequest): Pair<HttpStatus, String> {
        val path = request.uri.path
        requests += "STEAM ${request.method} $path ${request.headers.getFirst("Cookie").orEmpty()}"
        return HttpStatus.OK to when {
            "BeginAuth" in path -> {
                """{"response": {"client_id": "1", "request_id": "r", "challenge_url": "https://s.team/q/1/1"}}"""
            }

            "PollAuth" in path && !isConfirmed -> {
                """{"response": {"new_client_id": "2", "new_challenge_url": "https://s.team/q/1/2"}}"""
            }

            "PollAuth" in path -> {
                val content = """{"sub": "765", "exp": ${clock.now.plus(Duration.ofDays(200)).epochSecond}}"""
                val token = "a.${Base64.getUrlEncoder().withoutPadding().encodeToString(content.toByteArray())}.secret"
                """{"response": {"refresh_token": "$token", "account_name": "alice_steam"}}"""
            }

            "finalizelogin" in path -> {
                """{"transfer_info": [{"url": "https://store.steampowered.com/login/settoken",
                "params": {"nonce": "n", "auth": "a"}}]}"""
            }

            "results" in path -> {
                json.writeValueAsString(
                    mapOf("results_html" to """<a data-ds-appid="1" data-discount="100"></a>"""),
                )
            }

            "appdetails" in path -> {
                """{"1": {"data": {"name": "Comet Cats", "type": "game", "price_overview": {"discount_percent": 100},
                "package_groups": [{"subs": [{"packageid": 11, "is_free_license": true,
                "price_in_cents_with_discount": 0}]}]}}}"""
            }

            "addfreelicense" in path -> {
                "{}".also { steamLibrary = "11" }
            }

            else -> {
                """{"rgOwnedPackages": [$steamLibrary], "rgOwnedApps": []}"""
            }
        }
    }

    private fun logInToGog() {
        service.startLogin(bot.id, user.toCurrentUser(), "gog")
        service.finishLogin(
            bot.id,
            user.toCurrentUser(),
            "gog",
            "https://embed.gog.com/on_login_success?origin=client&code=c1",
        )
        claimer.check(gog, bot)
    }

    private fun claimAtGog() = accounts.findClaims(bot.id, GameStore.GOG).single()

    private fun createBot(owner: User, wanted: ClaimSettings = ClaimSettings(epicAndroid = false, epicIos = false)) =
        instances.save(
            Instance(
                owner.id,
                "GamesClaimer",
                null,
                null,
                emptyList(),
                listOf(GameStore.EPIC, GameStore.GOG, GameStore.STEAM),
                null,
                wanted,
                Instant.now(),
            ),
        )

    @BeforeEach
    fun setUpEpic() {
        user = createUser("alice")
        bot = createBot(user)
        val builder = RestClient.builder()
        MockRestServiceServer.bindTo(builder).build().expect(manyTimes(), anything()).andRespond { request ->
            val (status, body) = answer(request as MockClientHttpRequest)
            MockClientHttpResponse(body.toByteArray(), status).apply {
                headers.contentType = MediaType.APPLICATION_JSON
                headers.add("x-eresult", steamResult)
                if ("settoken" in request.uri.path) headers.add("Set-Cookie", "steamLoginSecure=secret-cookie; Path=/")
                nonce?.takeIf { status.isError }?.let { headers.add("DPoP-Nonce", it) }
            }
        }
        val events = ApplicationEventPublisher { (it as? UserNotification)?.let { sent -> news += sent.notification } }
        epic = EpicStore(EpicOffers(clock, builder.clone()), EpicClient(json, clock, builder.clone()), json)
        gog = GogStore(GogClient(builder.clone()), json, clock)
        steam = SteamStore(SteamOffers(clock, builder.clone()), SteamStoreClient(json, builder.clone()), json, clock)
        val stores = listOf(epic, gog, steam)
        claimer =
            StoreClaimer(stores, accounts, cipher, instances, updates, events, applicationTaskExecutor, clock)
        service = StoreServiceImpl(
            stores,
            accounts,
            browserStores,
            claimer,
            cipher,
            bots,
            instances,
            lifecycle,
            events,
            transactions,
            applicationTaskExecutor,
            clock,
        )
    }

    private fun account(store: GameStore = GameStore.EPIC) = accounts.find(bot.id, store)

    private fun logIn(bot: Instance = this.bot, owner: User = user) {
        service.startLogin(bot.id, owner.toCurrentUser(), "epic")
        assertTrue(service.checkLogin(bot.id, owner.toCurrentUser(), "epic").connected)
        claimer.check(epic, bot)
    }

    /** Returns the state of a login whose address the user has to bring back. */
    private fun startWithoutCode(): String {
        failures["deviceAuthorization"] = HttpStatus.FORBIDDEN to "{}"
        val login = service.startLogin(bot.id, user.toCurrentUser(), "epic")
        assertEquals(EpicClient.REDIRECT, login.redirect)
        assertContains(login.url, "redirect_uri=http%3A%2F%2F127.0.0.1%3A34112%2Flauncher%2Fauthorized")
        return Regex("state=([^&]+)").find(login.url)!!.groupValues[1]
    }

    private fun claim() = accounts.findClaims(bot.id, GameStore.EPIC).single()

    private fun count(path: String) = requests.count { path in it }

    @Test
    fun `claims a free game after the login`() {
        logIn()
        assertEquals(GameState.CLAIMED, claim().state)
        assertEquals(listOf<Notification>(GamesClaimed(listOf("Star Ferry"))), news)
        val account = account()!!
        assertEquals("Alice", account.displayName)
        assertNotNull(account.session)
        // Neither the tokens nor the address are readable in the database.
        val stored = jdbc.sql("SELECT * FROM bot_accounts").query().listOfRows().toString()
        assertFalse("secret" in stored || "epic.test" in stored)
        claimer.check(epic, bot)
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
        claimer.check(epic, bot)
        assertEquals(tries, count("quickPurchase"))
        assertEquals(listOf<Notification>(ClaimItYourself("Star Ferry", "Epic")), news)
        library = OWNED
        clock.now += Duration.ofHours(7)
        claimer.check(epic, bot)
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
        claimer.check(epic, bot)
        assertEquals(tries, count("quickPurchase"))
    }

    @Test
    fun `renews the login even if Epic does not tell what is free`() {
        logIn()
        val before = accounts.find(bot.id, GameStore.EPIC)!!.session
        failures["freeGamesPromotions"] = HttpStatus.BAD_GATEWAY to ""
        clock.now += Duration.ofHours(1)
        claimer.check(epic, bot)
        assertTrue(accounts.find(bot.id, GameStore.EPIC)!!.session != before)
    }

    @Test
    fun `finds a game whose answer got lost`() {
        failures["quickPurchase"] = HttpStatus.BAD_GATEWAY to ""
        logIn()
        assertEquals("no answer", claim().detail)
        library = OWNED
        clock.now += Duration.ofHours(2)
        claimer.check(epic, bot)
        assertEquals(GameState.CLAIMED, claim().state)
    }

    @Test
    fun `tells once about a game that it could not claim before its end`() {
        failures["entitlements"] = HttpStatus.SERVICE_UNAVAILABLE to ""
        logIn()
        assertEquals(emptyList(), news)
        // Some offers only last a day, so there is still time to try again.
        clock.now = Instant.parse("2026-01-14T17:00:00Z")
        claimer.check(epic, bot)
        assertEquals(emptyList(), news)
        clock.now = Instant.parse("2026-01-15T05:00:00Z")
        repeat(2) {
            claimer.check(epic, bot)
            clock.now += Duration.ofHours(2)
        }
        assertEquals(emptyList(), accounts.findClaims(bot.id, GameStore.EPIC))
        assertEquals(listOf<Notification>(ClaimItYourself("Star Ferry", "Epic")), news)
    }

    @Test
    fun `does not send users to a game when they have to log in again`() {
        failures["entitlements"] = HttpStatus.SERVICE_UNAVAILABLE to ""
        logIn()
        clock.now = Instant.parse("2026-01-15T05:00:00Z")
        failures["/token"] = HttpStatus.BAD_REQUEST to """{"errorCode": "errors.epic.invalid_refresh_token"}"""
        repeat(2) { claimer.check(epic, bot) }
        assertEquals(listOf<Notification>(StoreLoginNeeded("Epic")), news)
    }

    @Test
    fun `tells when Epic wants the user to confirm something first`() {
        val _ = service.startLogin(bot.id, user.toCurrentUser(), "epic")
        failures["/token"] = HttpStatus.BAD_REQUEST to """{"continuationUrl": "https://epic.test/secret",
            "errorCode": "errors.com.epicgames.oauth.corrective_action_required"}"""
        val error = assertFailsWith<BadGatewayException> { service.checkLogin(bot.id, user.toCurrentUser(), "epic") }
        assertContains(error.message.orEmpty(), "Open epicgames.com")
        assertFalse("epic.test" in error.message.orEmpty())
    }

    @Test
    fun `keeps the login alive and asks for a new one when it has ended`() {
        logIn()
        val before = accounts.find(bot.id, GameStore.EPIC)!!
        clock.now += Duration.ofHours(1)
        claimer.check(epic, bot)
        val renewed = accounts.find(bot.id, GameStore.EPIC)!!
        assertTrue(renewed.session != before.session && renewed.renewAt > before.renewAt)

        // A failure on the way is no reason to log in again.
        clock.now += Duration.ofHours(1)
        failures["/token"] = HttpStatus.BAD_GATEWAY to "<html>"
        claimer.check(epic, bot)
        assertEquals(renewed.session, accounts.find(bot.id, GameStore.EPIC)!!.session)

        failures["/token"] = HttpStatus.BAD_REQUEST to """{"errorCode": "errors.epic.invalid_refresh_token"}"""
        claimer.check(epic, bot)
        assertNull(accounts.find(bot.id, GameStore.EPIC)!!.session)
        assertEquals(StoreLoginNeeded("Epic"), news.last())
    }

    @Test
    fun `waits when Epic wants fewer requests`() {
        failures["entitlements"] = HttpStatus.TOO_MANY_REQUESTS to "{}"
        logIn()
        val asked = requests.size
        claimer.check(epic, bot)
        assertEquals(asked, requests.size)
        failures.clear()
        clock.now += Duration.ofMinutes(61)
        claimer.check(epic, bot)
        assertEquals(GameState.CLAIMED, claim().state)
    }

    @Test
    fun `answers with the nonce that Epic wants`() {
        val state = startWithoutCode()
        nonce = "abc"
        failures["/token"] = HttpStatus.BAD_REQUEST to """{"errorCode": "use_dpop_nonce"}"""
        assertTrue(
            runCatching {
                service.finishLogin(bot.id, user.toCurrentUser(), "epic", "${EpicClient.REDIRECT}?code=c1&state=$state")
            }.isFailure,
        )
        assertEquals(2, count("grant_type=authorization_code"))
    }

    @Test
    fun `an Epic account belongs to one bot`() {
        logIn()
        val bob = createUser("bob")
        val other = createBot(bob)
        val error = assertFailsWith<ConflictException> { logIn(other, bob) }
        assertContains(error.message.orEmpty(), "Another bot")
        service.disconnect(bot.id, user.toCurrentUser(), "epic")
        assertNull(account())
        logIn(other, bob)
        assertEquals("Alice", accounts.find(other.id, GameStore.EPIC)?.displayName)
        // Without its store, nobody would see it any more.
        patch("/instances/${other.id}", bob, """{"stores": ["steam"]}""")
        assertNull(accounts.find(other.id, GameStore.EPIC))
        other.stores = listOf(GameStore.EPIC)
        instances.save(other)
        logIn(other, bob)
        // It goes with its bot.
        instances.deleteById(other.id)
        assertNull(accounts.find(other.id, GameStore.EPIC))
    }

    @Test
    fun `only the owner logs in a bot, and only at its stores`() {
        val path = "/instances/${bot.id}/stores"
        post("$path/epic/login", createUser("root", UserRole.ADMIN)).andExpect { status { isForbidden() } }
        post("$path/epic/login", createUser("eve")).andExpect { status { isNotFound() } }
        post("$path/epic/login", null).andExpect { status { isUnauthorized() } }
        post("$path/prime/login", user).andExpect { status { isNotFound() } }
        bot.stores = listOf(GameStore.STEAM)
        instances.save(bot)
        post("$path/epic/login", user).andExpect { status { isBadRequest() } }
    }

    @Test
    fun `claims at Steam after a login with the app`() {
        isConfirmed = false
        val login = service.startLogin(bot.id, user.toCurrentUser(), "steam")
        assertEquals("https://s.team/q/1/1" to null, login.url to login.redirect)
        // Steam replaces the code while it waits.
        val waiting = service.checkLogin(bot.id, user.toCurrentUser(), "steam")
        assertEquals(StoreLoginState(connected = false, "https://s.team/q/1/2"), waiting)
        isConfirmed = true
        clock.now += Duration.ofSeconds(5)
        assertTrue(service.checkLogin(bot.id, user.toCurrentUser(), "steam").connected)
        claimer.check(steam, bot)
        assertEquals(GameState.CLAIMED, accounts.findClaims(bot.id, GameStore.STEAM).single().state)
        assertEquals(listOf<Notification>(GamesClaimed(listOf("Comet Cats"))), news)
        assertEquals("alice_steam", account(GameStore.STEAM)?.displayName)
        val stored = jdbc.sql("SELECT * FROM bot_accounts").query().listOfRows().toString()
        assertFalse("secret" in stored)
        claimer.check(steam, bot)
        assertEquals(1, count("addfreelicense"))
        assertTrue(
            requests.filter {
                "addfreelicense" in it
            }.all { "steamLoginSecure=secret-cookie; sessionid=" in it },
        )
        // The login does not last for ever.
        clock.now += Duration.ofDays(201)
        claimer.check(steam, bot)
        assertNull(account(GameStore.STEAM)?.session)
        assertEquals(StoreLoginNeeded("Steam"), news.last())
    }

    @Test
    fun `notices that a login with the Steam app was declined`() {
        service.startLogin(bot.id, user.toCurrentUser(), "steam")
        steamResult = "9"
        assertFailsWith<BadGatewayException> { service.checkLogin(bot.id, user.toCurrentUser(), "steam") }
        assertFailsWith<ConflictException> { service.checkLogin(bot.id, user.toCurrentUser(), "steam") }
    }

    @Test
    fun `takes over from the browser of the bot`() {
        bot.signedInStores = listOf(GameStore.EPIC, GameStore.GOG, GameStore.STEAM)
        instances.save(bot)
        // Never Epic, even if its login is known.
        assertEquals(listOf(GameStore.GOG, GameStore.STEAM), browserStores[reload(bot)])
        logInToGog()
        assertEquals(listOf(GameStore.STEAM), browserStores[reload(bot)])
        service.disconnect(bot.id, user.toCurrentUser(), "gog")
        assertEquals(listOf(GameStore.STEAM), browserStores[reload(bot)])
    }

    @Test
    fun `lists what it has claimed among the games of the bot`() {
        purchase = """{"quickPurchaseStatus": "CAPTCHA_VERIFY_FAILED"}"""
        grantsGame = false
        logIn()
        assertContains(service.games(bot.id).single().url!!, "1-n1-o1")
        get("/instances/${bot.id}/games", user).andExpect {
            jsonPath("$.accounts[0].name") { value("Alice") }
            jsonPath("$.games[0].title") { value("Star Ferry") }
            jsonPath("$.games[0].state") { value("open") }
        }
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.store_logins[0].store") { value("epic") }
            jsonPath("$.store_logins[0].state") { value("signed_in") }
            jsonPath("$.store_logins[0].connected") { value(true) }
        }
    }

    @Test
    fun `only looks for the bots that are on`() {
        logIn()
        requests.clear()
        val offers = "freeGamesPromotions"
        clock.now += Duration.ofHours(7)
        claimer.onStart(InstanceChanged(reload(bot)))
        claimer.checkAll()
        Thread.sleep(300)
        assertEquals(0, requests.size)
        claimer.onStart(InstanceChanged(reload(bot).apply { markAsStarting(clock.now, null) }))
        eventually { assertEquals(1, count(offers)) }
    }

    @Test
    fun `only accepts the address of the own login`() {
        put("/instances/${bot.id}/stores/epic/login", user, """{"address": "x"}""").andExpect {
            status { isConflict() }
        }
        post("/instances/${bot.id}/stores/epic/login/check", user).andExpect { status { isConflict() } }
        val state = startWithoutCode()
        listOf(
            "nonsense",
            "http://127.0.0.1:34112/launcher/authorized?code=c&state=other",
            "https://evil.test/launcher/authorized?code=c&state=$state",
            "${EpicClient.REDIRECT}?state=$state",
        ).forEach {
            assertFailsWith<BadRequestException> { service.finishLogin(bot.id, user.toCurrentUser(), "epic", it) }
        }
        service.finishLogin(bot.id, user.toCurrentUser(), "epic", "${EpicClient.REDIRECT}?code=c&state=$state")
        assertEquals("Alice", account()?.displayName)
    }

    @Test
    fun `connects once the user has confirmed`() {
        isConfirmed = false
        assertNull(service.startLogin(bot.id, user.toCurrentUser(), "epic").redirect)
        assertFalse(service.checkLogin(bot.id, user.toCurrentUser(), "epic").connected)
        isConfirmed = true
        // Epic is not asked more often than it wants.
        assertFalse(service.checkLogin(bot.id, user.toCurrentUser(), "epic").connected)
        assertEquals(1, count("grant_type=device_code"))
        clock.now += Duration.ofSeconds(10)
        failures["/exchange"] = HttpStatus.BAD_GATEWAY to ""
        assertFalse(service.checkLogin(bot.id, user.toCurrentUser(), "epic").connected)
        failures.clear()
        clock.now += Duration.ofSeconds(10)
        assertTrue(service.checkLogin(bot.id, user.toCurrentUser(), "epic").connected)
        assertEquals("Alice", account()?.displayName)
        // The first answer may have been lost, but Epic takes the code only once.
        assertTrue(service.checkLogin(bot.id, user.toCurrentUser(), "epic").connected)
        assertEquals(2, count("grant_type=device_code"))
    }

    @Test
    fun `starts again when the code has ended`() {
        service.startLogin(bot.id, user.toCurrentUser(), "epic")
        failures["/token"] = HttpStatus.BAD_REQUEST to """{"errorCode": "errors.com.epicgames.not_found"}"""
        assertFailsWith<BadGatewayException> { service.checkLogin(bot.id, user.toCurrentUser(), "epic") }
        assertFailsWith<ConflictException> { service.checkLogin(bot.id, user.toCurrentUser(), "epic") }
        repeat(9) { val _ = service.startLogin(bot.id, user.toCurrentUser(), "gog") }
        repeat(9) { val _ = service.startLogin(bot.id, user.toCurrentUser(), "epic") }
        assertFailsWith<TooManyRequestsException> { service.startLogin(bot.id, user.toCurrentUser(), "epic") }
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
        assertEquals(1, accounts.findClaims(bot.id, GameStore.EPIC).size)
        bot.claimSettings = ClaimSettings(epicDiscounts = true)
        instances.save(bot)
        // They all have the same item here, so the user already has them.
        claimer.check(epic, bot)
        val titles = accounts.findClaims(bot.id, GameStore.EPIC).map(StoreClaim::title).toSet()
        assertEquals(setOf("Star Ferry", "Calm Cats (Android)", "Tiny Train"), titles)
    }

    @Test
    fun `claims at GOG`() {
        logInToGog()
        assertEquals(GameState.CLAIMED, claimAtGog().state)
        assertEquals("alice_gog", account(GameStore.GOG)?.displayName)
        assertEquals(1, requests.count { "/giveaway/claim" in it })
        assertFalse("secret" in jdbc.sql("SELECT * FROM bot_accounts").query().listOfRows().toString())
        claimer.check(gog, bot)
        assertEquals(1, requests.count { "/giveaway/claim" in it })
    }

    @Test
    fun `tries the other address of GOG and then leaves it to the user`() {
        gogRefuses = setOf("www.gog.com")
        logInToGog()
        assertEquals(GameState.CLAIMED, claimAtGog().state)
        service.disconnect(bot.id, user.toCurrentUser(), "gog")
        jdbc.sql("DELETE FROM bot_claims").update()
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
        claimer.check(gog, bot)
        assertNotNull(account(GameStore.GOG)!!.session)
        gogRefusal = """{"error": "invalid_grant"}"""
        claimer.check(gog, bot)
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
        assertEquals(emptyList(), accounts.findClaims(bot.id, GameStore.EPIC))
        failures.clear()
        claimer.check(epic, bot)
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
        claimer.check(epic, bot)
        assertEquals("challenge", claim().detail)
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
