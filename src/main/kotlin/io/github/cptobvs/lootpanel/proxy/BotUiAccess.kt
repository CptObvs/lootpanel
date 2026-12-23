package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ForbiddenException
import io.github.cptobvs.lootpanel.common.UnauthorizedException
import io.github.cptobvs.lootpanel.security.TokenService
import io.github.cptobvs.lootpanel.user.CurrentUser
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component

/** Checks every request for a bot's web UI, as Spring Security lets them all through. */
@Component
class BotUiAccess(private val tokens: TokenService, private val locator: BotUiLocator) {
    fun authorize(instanceId: String, request: HttpServletRequest): BotUiTarget {
        val user = findUser(instanceId, request)
            ?: throw UnauthorizedException("Your access to this page has expired. Open it again from the panel.")
        requireSameOrigin(request)
        val publicPath = BotUiTarget.publicPath(request.contextPath, instanceId)
        val pathAndQuery = pathBelow(publicPath, request) + request.queryString?.let { "?$it" }.orEmpty()
        return BotUiTarget(publicPath, locator.requirePort(instanceId, user), pathAndQuery)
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

        /** Dot segments and encoded slashes, which servers resolve differently. */
        private val AMBIGUOUS_PATH = Regex("""/(\.|%2e){1,2}(/|$)|%2f|%5c|\\""", RegexOption.IGNORE_CASE)
    }
}
