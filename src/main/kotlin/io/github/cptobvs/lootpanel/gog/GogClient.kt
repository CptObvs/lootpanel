package io.github.cptobvs.lootpanel.gog

import com.fasterxml.jackson.annotation.JsonProperty
import io.github.cptobvs.lootpanel.store.StoreLoginEnded
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpClientErrorException.Unauthorized
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import org.springframework.web.util.UriComponentsBuilder
import java.time.Instant
import java.time.OffsetDateTime

data class GogTokens(
    @param:JsonProperty("access_token") val accessToken: String,
    @param:JsonProperty("refresh_token") val refreshToken: String,
    @param:JsonProperty("expires_in") val expiresIn: Long,
) {
    override fun toString() = "GogTokens"
}

data class GogUser(
    @param:JsonProperty("isLoggedIn") val isLoggedIn: Boolean = false,
    @param:JsonProperty("userId") val id: String?,
    val username: String?,
    val country: String?,
)

data class GogGiveaway(val id: String, val title: String, val endsAt: Instant)

/**
 * What GOG Galaxy can do, as far as LootPanel needs it. GOG's website claims with the same kind of token.
 * The addresses of the tokens contain secrets, so they must not get into a log.
 */
@Component
class GogClient(builder: RestClient.Builder) {
    private val http = builder.defaultHeader(HttpHeaders.USER_AGENT, "LootPanel").build()

    val loginUrl = UriComponentsBuilder.fromUriString("https://auth.gog.com/auth")
        .queryParam("client_id", CLIENT_ID)
        .queryParam("redirect_uri", "{redirect}")
        .queryParam("response_type", "code")
        .queryParam("layout", "client2")
        .encode().buildAndExpand(REDIRECT).toUriString()

    fun login(code: String): GogTokens =
        token("grant_type=authorization_code&code={code}&redirect_uri={redirect}", code, REDIRECT)

    fun renew(refreshToken: String): GogTokens = token("grant_type=refresh_token&refresh_token={token}", refreshToken)

    private fun token(query: String, vararg values: String): GogTokens = try {
        http.get().uri("$TOKEN&$query", *values).retrieve().body<GogTokens>() ?: throw RestClientException("no token")
    } catch (e: HttpClientErrorException) {
        // Anything else is a failure on the way, after which the login still works.
        if ("\"error\"" !in e.responseBodyAsString) throw e
        // The code says enough, and the answer may be about the account.
        throw StoreLoginEnded(e.statusCode.toString())
    }

    /** Also answers without a valid token. */
    fun user(accessToken: String): GogUser = http.get().uri("$EMBED/userData.json")
        .headers { it.setBearerAuth(accessToken) }.retrieve().body<GogUser>() ?: throw RestClientException("no user")

    /** Null if there is none. */
    fun giveaway(): GogGiveaway? {
        val section = http.get().uri(SECTIONS).retrieve().body<Page>()?.sections.orEmpty()
            .find { it.type == "GIVEAWAY_SECTION" } ?: return null
        val found = http.get().uri(SECTION, section.id).retrieve().body<Section>()?.properties ?: return null
        val product = found.product ?: return null
        return GogGiveaway(product.id, product.title, found.end?.toInstant() ?: return null)
    }

    fun library(accessToken: String): Set<String> = http.get().uri("$EMBED/user/data/games")
        .headers { it.setBearerAuth(accessToken) }.retrieve().body<Library>()?.owned.orEmpty().toSet()

    /** Whether the user has claimed the current giveaway. */
    fun isClaimed(accessToken: String): Boolean = try {
        giveaway<Status>(HttpMethod.GET, "status", accessToken)?.isClaimed == true
    } catch (_: HttpClientErrorException.NotFound) {
        false
    }

    /** Returns what GOG says about it. Null means that the user has it now. */
    fun claim(accessToken: String): String? = giveaway<Message>(HttpMethod.POST, "claim", accessToken)?.message

    /** GOG has the same address twice. It is not documented which one takes the token of Galaxy. */
    private inline fun <reified T : Any> giveaway(method: HttpMethod, action: String, accessToken: String): T? {
        val ask = { host: String ->
            http.method(method).uri("$host/giveaway/$action")
                .headers { it.setBearerAuth(accessToken) }
                .apply { if (method == HttpMethod.POST) contentType(MediaType.APPLICATION_JSON).body("{}") }
                .retrieve().body<T>()
        }
        return try {
            ask(WEBSITE)
        } catch (_: Unauthorized) {
            ask(EMBED)
        }
    }

    private data class Page(val sections: List<SectionEntry>?)

    private data class SectionEntry(
        @param:JsonProperty("sectionId") val id: String,
        @param:JsonProperty("sectionType") val type: String?,
    )

    private data class Section(val properties: Properties?)

    private data class Properties(
        @param:JsonProperty("endDate") val end: OffsetDateTime?,
        val product: Product?,
    )

    private data class Product(val id: String, val title: String)

    private data class Library(val owned: List<String>?)

    private data class Status(
        @param:JsonProperty("isClaimed") val isClaimed: Boolean = false,
    )

    private data class Message(val message: String?)

    companion object {
        const val REDIRECT = "https://embed.gog.com/on_login_success?origin=client"

        /** Those of GOG Galaxy. They are the same for everyone, so they are no secret. */
        private const val CLIENT_ID = "46899977096215655"
        private const val CLIENT_SECRET = "9d85c43b1482497dbbce61f6e4aa173a433796eeae2ca8c5f6129f2dc4de46d9"
        private const val TOKEN =
            "https://auth.gog.com/token?client_id=$CLIENT_ID&client_secret=$CLIENT_SECRET"
        private const val WEBSITE = "https://www.gog.com"
        private const val EMBED = "https://embed.gog.com"
        private const val REGION = "countryCode=DE&locale=en-US&currencyCode=EUR"
        private const val SECTIONS = "https://sections.gog.com/v1/pages/2f?$REGION"
        private const val SECTION = "https://sections.gog.com/v1/pages/2f/sections/{id}?$REGION"
    }
}
