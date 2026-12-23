package io.github.cptobvs.lootpanel.kick

import io.github.cptobvs.lootpanel.bot.BotKeys
import io.github.cptobvs.lootpanel.bot.text
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.KickLogin
import io.github.cptobvs.lootpanel.proxy.BotUiClient
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpRequest.BodyPublishers
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant

/** The API of Lurkloot. */
@Component
class KickClient(private val http: BotUiClient, private val keys: BotKeys, private val json: JsonMapper) {
    /** Null while the bot is still checking or cannot reach Kick. */
    fun login(instance: Instance): KickLogin? {
        val kick = call(instance, HttpMethod.GET, "", STATUS_TIMEOUT).path("platforms").path("kick")
        kick.path("deviceLogin").takeIf { it.text("status") == PENDING }?.let { return toLogin(it) }
        val auth = kick.path("auth")
        val hasToken = instance.kickToken != null
        return when {
            auth.text("status") == "healthy" -> KickLogin(signedIn = true)

            auth.text("status") in SIGNED_OUT -> KickLogin(signedIn = false, tokenFailed = hasToken)

            // Kick gives an empty answer to a wrong token, which the bot takes for a problem of Kick.
            hasToken && auth.text("reasonCode") in UNCONFIRMED -> KickLogin(signedIn = false, tokenFailed = true)

            else -> null
        }
    }

    /** Ask Kick for a new link and code. The bot notices by itself when the user has confirmed them. */
    fun startLogin(instance: Instance): KickLogin =
        toLogin(call(instance, HttpMethod.POST, "/kick/device-login", LOGIN_TIMEOUT).path("deviceLogin"))

    /** The link comes from the bot, so it must not lead anywhere else. */
    private fun toLogin(login: JsonNode): KickLogin {
        val url = login.text("verificationUrl")?.takeIf { it.startsWith(LOGIN_PAGE) }
        val code = login.text("userCode")
        if (url == null || code == null) throw BadGatewayException(UNEXPECTED)
        return KickLogin(signedIn = false, url, code, login.text("expiresAt")?.let(::parseTime))
    }

    private fun call(instance: Instance, method: HttpMethod, path: String, timeout: Duration): JsonNode {
        val port = instance.port ?: throw ConflictException("The bot is not running")
        val headers = HttpHeaders().apply {
            setBearerAuth(keys.keyFor(instance.id))
            contentType = MediaType.APPLICATION_JSON
        }
        val body = if (method == HttpMethod.POST) BodyPublishers.ofString("{}") else BodyPublishers.noBody()
        val uri = URI("http://127.0.0.1:$port/v1/session/auth$path")
        val response = http.fetch(uri, method.name(), headers, body, timeout, MAX_BYTES)
        if (response.statusCode() != HttpStatus.OK.value()) throw BadGatewayException(UNEXPECTED)
        return try {
            json.readTree(response.body())
        } catch (_: JacksonException) {
            throw BadGatewayException(UNEXPECTED)
        }
    }

    private fun parseTime(text: String): Instant? = try {
        Instant.parse(text)
    } catch (_: DateTimeException) {
        null
    }

    private companion object {
        const val MAX_BYTES = 64L * 1024

        /** Short, because the bots are checked one after the other. */
        val STATUS_TIMEOUT: Duration = Duration.ofSeconds(5)

        /** The bot asks Kick for the code. */
        val LOGIN_TIMEOUT: Duration = Duration.ofSeconds(30)
        const val PENDING = "pending"
        const val LOGIN_PAGE = "https://kick.com/"
        const val UNEXPECTED = "The bot could not start the login. The console may show why."
        val SIGNED_OUT = setOf("missing_credentials", "invalid_credentials")
        val UNCONFIRMED = setOf("platform_unavailable", "security_policy_blocked")
    }
}
