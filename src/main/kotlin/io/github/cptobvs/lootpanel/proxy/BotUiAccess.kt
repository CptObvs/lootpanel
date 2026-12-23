package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ForbiddenException
import io.github.cptobvs.lootpanel.common.UnauthorizedException
import io.github.cptobvs.lootpanel.security.TokenService
import io.github.cptobvs.lootpanel.user.CurrentUser
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException

/** Checks every request for a bot's web UI, as Spring Security lets them all through. */
@Component
class BotUiAccess(
    private val tokens: TokenService,
    private val locator: BotUiLocator,
    private val properties: BotUiProperties,
) {
    fun authorize(instanceId: String, request: HttpServletRequest): BotUiTarget {
        requireOwnPort(request)
        val user = findUser(instanceId, request)
            ?: throw UnauthorizedException(EXPIRED)
        requireSameOrigin(request)
        val publicPath = BotUiTarget.publicPath(request.contextPath, instanceId)
        val pathAndQuery = pathBelow(publicPath, request) + request.queryString?.let { "?$it" }.orEmpty()
        return BotUiTarget(publicPath, locator.requirePort(instanceId, user), pathAndQuery)
    }

    /**
     * Whether a connection that was once authorized may go on: the password may have changed, the user may be
     * blocked or the bot gone. The function outlives the request, so it must not use it.
     */
    fun permission(instanceId: String, request: HttpServletRequest): () -> Boolean {
        val token = request.cookies.orEmpty().firstOrNull { it.name == COOKIE_NAME }?.value.orEmpty()
        return {
            try {
                tokens.verifyUiToken(token, instanceId)?.let { locator.requirePort(instanceId, it) } != null
            } catch (_: ResponseStatusException) {
                false
            }
        }
    }

    /** On the port of the panel, scripts of the UI could read its login. */
    fun requireOwnPort(request: HttpServletRequest) {
        val host = request.getHeader(HttpHeaders.HOST).orEmpty()
        val port = PORT.find(host)?.value?.toIntOrNull() ?: if (request.isSecure) HTTPS_PORT else HTTP_PORT
        if (port != properties.port) throw ForbiddenException("Web interfaces only open on their own port")
    }

    private fun findUser(instanceId: String, request: HttpServletRequest): CurrentUser? =
        request.cookies.orEmpty().firstOrNull { it.name == COOKIE_NAME }
            ?.let { tokens.verifyUiToken(it.value, instanceId) }

    /** Browsers send the origin with everything that another site could use for an attack. */
    private fun requireSameOrigin(request: HttpServletRequest) {
        val origin = request.getHeader(HttpHeaders.ORIGIN) ?: return
        val originHost = origin.substringAfter("://")
        if (!originHost.equals(request.getHeader(HttpHeaders.HOST), ignoreCase = true)) {
            throw ForbiddenException("Requests from other websites are not allowed")
        }
    }

    /** Works on the undecoded path, so that the bot gets exactly what the browser asked for. */
    private fun pathBelow(publicPath: String, request: HttpServletRequest): String {
        val path = request.requestURI.removePrefix(publicPath).ifEmpty { "/" }
        val isBelow = request.requestURI.startsWith(publicPath) && path.startsWith("/")
        if (!isBelow || AMBIGUOUS_PATH.containsMatchIn(path)) throw BadRequestException("Invalid path")
        return path
    }

    companion object {
        /** Holds the UI token. Its path keeps the UIs of several bots apart. */
        const val COOKIE_NAME = "bot_ui_token"
        const val EXPIRED = "Your access to this page has expired. Open it again from the panel."
        private const val HTTP_PORT = 80
        private const val HTTPS_PORT = 443
        private val PORT = Regex("(?<=:)\\d+$")

        /** Dot segments and encoded slashes, which servers resolve differently. */
        private val AMBIGUOUS_PATH = Regex("""/(\.|%2e){1,2}(/|$)|%2f|%5c|\\""", RegexOption.IGNORE_CASE)
    }
}
