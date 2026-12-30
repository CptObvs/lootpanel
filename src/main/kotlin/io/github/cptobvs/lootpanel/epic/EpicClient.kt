package io.github.cptobvs.lootpanel.epic

import com.fasterxml.jackson.annotation.JsonProperty
import io.github.cptobvs.lootpanel.notification.PushEncryption
import io.github.cptobvs.lootpanel.store.StoreLoginEnded
import io.github.cptobvs.lootpanel.store.StoreOffer
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import org.springframework.web.client.body
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.net.URI
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** @property renewAt when to exchange the tokens for new ones */
data class EpicTokens(val accountId: String, val session: EpicSession, val renewAt: Instant)

/** Lets a user log in with one click. Only the address is for the user. */
class EpicCode(val url: String, val secret: String)

data class EpicProfile(
    @param:JsonProperty("displayName") val displayName: String,
    val country: String,
)

/** A thing in a library: the namespace and the id in the catalog. */
data class EpicItem(val namespace: String, val id: String)

/** @property items what a user has afterwards */
data class EpicOfferDetails(val isFree: Boolean, val items: List<EpicItem>)

/**
 * What the launcher of Epic can do, as far as LootPanel needs it. The user logs in on Epic's own page, so
 * LootPanel never sees a password. Where Epic wants a captcha, it stays with the user.
 */
@Component
class EpicClient(private val json: JsonMapper, private val clock: Clock, builder: RestClient.Builder) {
    private val http = builder.defaultHeader(HttpHeaders.USER_AGENT, "LootPanel").build()

    /** Epic's launcher may not ask for one, so this starts like a game on a console. */
    fun requestCode(): EpicCode {
        val app = postForm<AppToken>("oauth/token", "grant_type" to "client_credentials") {
            it.setBasicAuth(CONSOLE_ID, CONSOLE_SECRET)
        }
        val answer = postForm<Code>("oauth/deviceAuthorization", "prompt" to "login") {
            it.setBearerAuth(app.accessToken)
        }
        return EpicCode(answer.url, answer.secret)
    }

    /** A token for [exchange]. Null until the user has confirmed the [code], and works only once after that. */
    fun confirm(code: EpicCode): String? = try {
        postForm<Token>("oauth/token", "grant_type" to "device_code", "device_code" to code.secret) {
            it.setBasicAuth(CONSOLE_ID, CONSOLE_SECRET)
        }.accessToken
    } catch (e: RestClientResponseException) {
        if (errorCode(e) != PENDING) throw failure(e)
        null
    }

    private inline fun <reified T : Any> postForm(
        path: String,
        vararg fields: Pair<String, String>,
        noinline login: (HttpHeaders) -> Unit,
    ): T = http.post().uri("$ACCOUNT/$path").headers(login)
        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
        .body(LinkedMultiValueMap<String, String>().apply { setAll(fields.toMap()) })
        .retrieve().body<T>() ?: throw RestClientException("no answer")

    /** Afterwards Epic sends the browser to [REDIRECT], where nobody answers. The address has the code. */
    fun loginUrl(state: String, verifier: String): String {
        val challenge = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())
        return UriComponentsBuilder.fromUriString("https://www.epicgames.com/id/login")
            .queryParam("client_id", CLIENT_ID)
            .queryParam("response_type", "code")
            .queryParam("redirect_uri", "{redirect}")
            .queryParam("scopes", "{scopes}")
            .queryParam("code_challenge", PushEncryption.encode(challenge))
            .queryParam("code_challenge_method", "S256")
            .queryParam("state", state)
            .queryParam("prompt", "select_account")
            .encode().buildAndExpand(REDIRECT, "basic_profile friends_list country presence").toUriString()
    }

    fun login(code: String, verifier: String, key: LoginKey): EpicTokens {
        val first = token(
            key,
            "grant_type" to "authorization_code",
            "code" to code,
            "code_verifier" to verifier,
            "redirect_uri" to REDIRECT,
            "token_type" to "eas",
        )
        return exchange(first.accessToken, key)
    }

    /** Only the second kind of token may claim games. */
    fun exchange(first: String, key: LoginKey): EpicTokens {
        val exchange = try {
            http.get().uri("$ACCOUNT/oauth/exchange?consumingClientId=$CLIENT_ID")
                .headers { it.setBearerAuth(first) }.retrieve().body<Exchange>()
        } catch (e: RestClientResponseException) {
            throw failure(e)
        } ?: throw RestClientException("no code")
        return token(
            key,
            "grant_type" to "exchange_code",
            "exchange_code" to exchange.code,
            "token_type" to "eg1",
        ).toTokens(key)
    }

    /** The old tokens stop working at once. */
    fun renew(session: EpicSession): EpicTokens {
        val key = session.key()
        return token(
            key,
            "grant_type" to "refresh_token",
            "refresh_token" to session.refreshToken,
            "token_type" to "eg1",
        ).toTokens(key)
    }

    fun profile(accountId: String, session: EpicSession): EpicProfile =
        get<EpicProfile>("$ACCOUNT/public/account/$accountId", session)

    /** Asked right before claiming, so that LootPanel never buys anything. */
    fun details(offer: StoreOffer, country: String): EpicOfferDetails {
        val variables = mapOf("namespace" to offer.namespace, "id" to offer.id, "country" to country)
        val found = http.post().uri(EpicOffers.SEARCH_URL).body(mapOf("query" to OFFER, "variables" to variables))
            .retrieve().body<Answer>()?.data?.catalog?.offer ?: throw RestClientException("no offer")
        val price = found.price?.total
        return EpicOfferDetails(
            isFree = price != null && price.now == 0L && price.before > 0,
            items = found.items.orEmpty(),
        )
    }

    fun library(accountId: String, session: EpicSession): Set<EpicItem> {
        val items = mutableSetOf<EpicItem>()
        var start = 0
        do {
            val url = "$ENTITLEMENTS/account/$accountId/entitlements?start=$start&count=$PAGE"
            val page = get<List<Entitlement>>(url, session)
            page.filter { it.status == "ACTIVE" }.mapTo(items) { EpicItem(it.namespace, it.itemId) }
            start += PAGE
        } while (page.size == PAGE && start < MAX_ITEMS)
        return items
    }

    /** Returns what Epic has decided, or its reason against it, in upper case. Success only counts in the library. */
    fun claim(accountId: String, session: EpicSession, offer: StoreOffer): String {
        val line = mapOf("offerId" to offer.id, "quantity" to 1, "namespace" to offer.namespace)
        val answer = try {
            purchase(accountId, session, line)
        } catch (e: HttpClientErrorException) {
            // All others are about the login or the number of requests.
            errorCode(e)?.takeIf { e.statusCode in DECISIONS } ?: throw e
        }
        // It gets into the log.
        return answer.uppercase().filter { it.isLetter() || it in "._" }.take(MAX_ANSWER)
    }

    private fun purchase(accountId: String, session: EpicSession, line: Map<String, Any>): String =
        http.post().uri("$PURCHASES/identities/$accountId/quickPurchase")
            .headers { it.setBearerAuth(session.accessToken) }
            .body(mapOf("salesChannel" to "Linux-Store-EGSLauncherV2", "lineOffers" to listOf(line)))
            .retrieve().body<Purchase>()?.status.orEmpty()

    fun logOut(session: EpicSession) {
        http.delete().uri("$ACCOUNT/oauth/sessions/kill/{token}", session.accessToken)
            .headers { it.setBearerAuth(session.accessToken) }.retrieve().toBodilessEntity()
    }

    private inline fun <reified T : Any> get(url: String, session: EpicSession): T =
        http.get().uri(url).headers { it.setBearerAuth(session.accessToken) }.retrieve().body<T>()
            ?: throw RestClientException("no answer")

    private fun token(key: LoginKey, vararg fields: Pair<String, String>): Token = try {
        requestToken(key, fields.toMap(), nonce = null)
    } catch (e: RestClientResponseException) {
        // Epic may want a proof with this number.
        val nonce = e.responseHeaders?.getFirst("DPoP-Nonce") ?: throw failure(e)
        try {
            requestToken(key, fields.toMap(), nonce)
        } catch (second: RestClientResponseException) {
            throw failure(second)
        }
    }

    private fun requestToken(key: LoginKey, fields: Map<String, String>, nonce: String?): Token {
        val url = URI("$ACCOUNT/oauth/token")
        return http.post().uri(url)
            .headers { it.setBasicAuth(CLIENT_ID, CLIENT_SECRET) }
            .header("DPoP", key.proof(url, clock.instant(), nonce))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(LinkedMultiValueMap<String, String>().apply { setAll(fields) })
            .retrieve().body<Token>() ?: throw RestClientException("no token")
    }

    /** Epic's own errors are JSON. Everything else is a failure on the way, after which the login still works. */
    private fun failure(e: RestClientResponseException): Exception =
        errorCode(e)?.takeIf { e.statusCode in REFUSALS }?.let { code ->
            // The answer also has an address, which nobody shall trust blindly.
            StoreLoginEnded(code, CONFIRM_FIRST.takeIf { code.endsWith(CORRECTION) })
        } ?: e

    private fun errorCode(e: RestClientResponseException): String? = try {
        json.readValue<EpicError>(e.responseBodyAsString).code
    } catch (_: JacksonException) {
        null
    }

    private fun Token.toTokens(key: LoginKey): EpicTokens {
        val refresh = refreshToken ?: throw RestClientException("no refresh token")
        return EpicTokens(
            accountId = accountId,
            session = EpicSession(accessToken, refresh, key.private, key.public),
            // Early enough for the server to be off for a while.
            renewAt = clock.instant() + Duration.ofSeconds(expiresIn / 2),
        )
    }

    private data class Token(
        @param:JsonProperty("access_token") val accessToken: String,
        @param:JsonProperty("refresh_token") val refreshToken: String?,
        @param:JsonProperty("expires_in") val expiresIn: Long,
        @param:JsonProperty("account_id") val accountId: String,
    )

    private data class AppToken(
        @param:JsonProperty("access_token") val accessToken: String,
    )

    private data class Code(
        @param:JsonProperty("verification_uri_complete") val url: String,
        @param:JsonProperty("device_code") val secret: String,
    )

    private data class EpicError(
        @param:JsonProperty("errorCode") val code: String?,
    )

    private data class Exchange(val code: String)

    private data class Entitlement(
        val namespace: String,
        @param:JsonProperty("catalogItemId") val itemId: String,
        val status: String?,
    )

    private data class Purchase(
        @param:JsonProperty("quickPurchaseStatus") val status: String?,
    )

    private data class Answer(val data: Data?)

    private data class Data(
        @param:JsonProperty("Catalog") val catalog: Catalog?,
    )

    private data class Catalog(
        @param:JsonProperty("catalogOffer") val offer: Details?,
    )

    private data class Details(val items: List<EpicItem>?, val price: Price?)

    private data class Price(
        @param:JsonProperty("totalPrice") val total: Total?,
    )

    private data class Total(
        @param:JsonProperty("originalPrice") val before: Long,
        @param:JsonProperty("discountPrice") val now: Long,
    )

    companion object {
        /** Where the launcher would wait for the browser. */
        const val REDIRECT = "http://127.0.0.1:34112/launcher/authorized"

        /** Those of Epic's launcher. They are the same for everyone, so they are no secret. */
        private const val CLIENT_ID = "c85f4c6238b04d3399bc0080e83b83fc"
        private const val CLIENT_SECRET = "1371757d-23ee-4676-90cc-f6948e98b7ed"

        /** Those of Fortnite on a console, also the same for everyone. */
        private const val CONSOLE_ID = "98f7e42c2e3a4f86a74eb43fbb41ed39"
        private const val CONSOLE_SECRET = "0a2449a2-001a-451e-afec-3e812901c4d7"
        private const val PENDING = "errors.com.epicgames.account.oauth.authorization_pending"

        /** For example new terms, which only the user may accept. */
        private const val CORRECTION = "corrective_action_required"
        private const val CONFIRM_FIRST =
            "Epic wants you to confirm something in your account first. " +
                "Open epicgames.com, confirm it and connect again."
        private const val ACCOUNT = "https://account-public-service-prod03.ol.epicgames.com/account/api"
        private const val ENTITLEMENTS = "https://entitlement-public-service-prod08.ol.epicgames.com/entitlement/api"
        private const val PURCHASES =
            "https://purchase-service-prod-public.cdce.live.use1a.on.epicgames.com/purchase/api"
        private const val OFFER = "query(\$namespace: String!, \$id: String!, \$country: String!) { Catalog { " +
            "catalogOffer(namespace: \$namespace, id: \$id) { items { id namespace } " +
            "price(country: \$country) { totalPrice { originalPrice discountPrice } } } } }"
        private const val PAGE = 1000
        private const val MAX_ITEMS = 50_000
        private const val MAX_ANSWER = 100
        private val REFUSALS = listOf(400, 401, 403).map(HttpStatusCode::valueOf)

        /** With these, Epic says something about the game. */
        private val DECISIONS = listOf(400, 403, 409, 422).map(HttpStatusCode::valueOf)
    }
}
