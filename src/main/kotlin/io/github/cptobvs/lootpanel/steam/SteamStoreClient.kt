package io.github.cptobvs.lootpanel.steam

import com.fasterxml.jackson.annotation.JsonProperty
import io.github.cptobvs.lootpanel.epic.randomText
import io.github.cptobvs.lootpanel.store.StoreLoginEnded
import org.springframework.http.HttpHeaders
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.util.MultiValueMap
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import org.springframework.web.client.toEntity
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.util.Base64

/**
 * A login that waits for the Steam app.
 *
 * @property url to be scanned with the app, or opened on the phone. Steam replaces it after some seconds.
 */
class SteamLoginCode(val requestId: String, var clientId: String, var url: String)

/** What lasts of a login, about half a year. */
data class SteamSession(val token: String, val accountId: String, val endsAt: Instant) {
    override fun toString() = "SteamSession"
}

/** Cookies of the shop. */
class SteamVisit(val sessionId: String, val cookie: String)

data class SteamLibrary(val packages: Set<Long>, val apps: Set<Long>)

/** Steam's own website, as far as LootPanel needs it. Nothing of that is documented. */
@Component
class SteamStoreClient(private val json: JsonMapper, builder: RestClient.Builder) {
    private val http = builder.defaultHeader(HttpHeaders.USER_AGENT, "LootPanel").build()

    fun startLogin(): SteamLoginCode {
        val login =
            post("$LOGINS/BeginAuthSessionViaQR/v1", "device_friendly_name" to "LootPanel", "platform_type" to WEB)
                .body?.response ?: throw RestClientException("no login")
        return SteamLoginCode(
            login.requestId ?: throw RestClientException("no request"),
            login.clientId ?: throw RestClientException("no client"),
            login.url ?: throw RestClientException("no address"),
        )
    }

    /** Null until the user has confirmed it in the app. */
    fun confirm(code: SteamLoginCode): Pair<SteamSession, String>? {
        val answer = post(
            "$LOGINS/PollAuthSessionStatus/v1",
            "client_id" to code.clientId,
            "request_id" to code.requestId,
        )
        val result = answer.headers.getFirst("x-eresult")
        if (result in REFUSED) throw StoreLoginEnded("result $result")
        val login = answer.body?.response ?: return null
        login.newClientId?.let { code.clientId = it }
        login.newUrl?.let { code.url = it }
        return session(login.token ?: return null) to login.accountName.orEmpty()
    }

    /** The token tells whose it is and how long it lasts. */
    private fun session(token: String): SteamSession {
        val parts = token.split('.')
        if (parts.size != JWT_PARTS) throw RestClientException("unknown token")
        val content = json.readValue(Base64.getUrlDecoder().decode(parts[1]), TokenContent::class.java)
        return SteamSession(token, content.accountId, Instant.ofEpochSecond(content.endsAt))
    }

    /** Logs in to the shop, as a browser does on each of Steam's pages. */
    fun open(session: SteamSession): SteamVisit {
        val sessionId = randomText(SESSION_BYTES)
        val login = http.post().uri("https://login.steampowered.com/jwt/finalizelogin")
            .header(HttpHeaders.ORIGIN, COMMUNITY).header(HttpHeaders.REFERER, "$COMMUNITY/")
            .body(form("nonce" to session.token, "sessionid" to sessionId, "redir" to "$COMMUNITY/login/home/?goto="))
            .retrieve().body<Transfers>() ?: throw RestClientException("no login")
        if (login.error != null) {
            val reason = "result ${login.error}"
            // Anything else is a failure on the way, after which the login still works.
            throw if (login.error in ENDED) StoreLoginEnded(reason) else RestClientException(reason)
        }
        val target = login.targets?.find { it.url == "$SHOP/login/settoken" } ?: throw RestClientException("no shop")
        val fields = target.params.entries.map { it.key to it.value } + ("steamID" to session.accountId)
        val cookie = http.post().uri(target.url).body(form(*fields.toTypedArray())).retrieve().toBodilessEntity()
            .headers[HttpHeaders.SET_COOKIE].orEmpty().find { it.startsWith(LOGIN_COOKIE) }?.substringBefore(';')
            ?: throw RestClientException("no cookie")
        return SteamVisit(sessionId, "$cookie; sessionid=$sessionId")
    }

    fun library(visit: SteamVisit): SteamLibrary {
        // The number keeps Steam from answering with an old list.
        val answer = http.get().uri("$SHOP/dynamicstore/userdata/?t={time}", System.nanoTime())
            .header(HttpHeaders.COOKIE, visit.cookie).retrieve().body<UserData>()
        return SteamLibrary(answer?.packages.orEmpty().toSet(), answer?.apps.orEmpty().toSet())
    }

    /** Fails if Steam does not want to. */
    fun claim(visit: SteamVisit, packageId: Long) {
        val _ = http.post().uri("$SHOP/freelicense/addfreelicense/{id}", packageId)
            .header(HttpHeaders.COOKIE, visit.cookie)
            .body(form("ajax" to "true", "sessionid" to visit.sessionId)).retrieve().toBodilessEntity()
    }

    private fun post(url: String, vararg fields: Pair<String, String>): ResponseEntity<Answer<Login>> =
        http.post().uri(url).body(form(*fields)).retrieve().toEntity<Answer<Login>>()

    private fun form(vararg fields: Pair<String, String>): MultiValueMap<String, String> =
        LinkedMultiValueMap<String, String>().apply { fields.forEach { (name, value) -> add(name, value) } }

    private data class Answer<T>(val response: T?)

    private data class Login(
        @param:JsonProperty("request_id") val requestId: String?,
        @param:JsonProperty("client_id") val clientId: String?,
        @param:JsonProperty("challenge_url") val url: String?,
        @param:JsonProperty("new_client_id") val newClientId: String?,
        @param:JsonProperty("new_challenge_url") val newUrl: String?,
        @param:JsonProperty("refresh_token") val token: String?,
        @param:JsonProperty("account_name") val accountName: String?,
    )

    private data class TokenContent(
        @param:JsonProperty("sub") val accountId: String,
        @param:JsonProperty("exp") val endsAt: Long,
    )

    private data class Transfers(
        val error: Int?,
        @param:JsonProperty("transfer_info") val targets: List<Transfer>?,
    )

    private data class Transfer(val url: String, val params: Map<String, String>)

    private data class UserData(
        @param:JsonProperty("rgOwnedPackages") val packages: List<Long>?,
        @param:JsonProperty("rgOwnedApps") val apps: List<Long>?,
    )

    private companion object {
        const val LOGINS = "https://api.steampowered.com/IAuthenticationService"
        const val SHOP = "https://store.steampowered.com"
        const val COMMUNITY = "https://steamcommunity.com"
        const val LOGIN_COOKIE = "steamLoginSecure="

        /** A browser, which is what LootPanel is for Steam. */
        const val WEB = "2"

        /** Results of Steam: declined, expired. */
        val REFUSED = setOf("9", "27")

        /** Invalid, denied, revoked and expired. */
        val ENDED = setOf(8, 15, 26, 27)
        const val JWT_PARTS = 3
        const val SESSION_BYTES = 12
    }
}
