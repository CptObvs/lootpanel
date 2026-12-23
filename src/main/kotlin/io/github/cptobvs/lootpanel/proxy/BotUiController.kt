package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.Hidden
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.CacheControl
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseCookie
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.net.URI

@Tag(name = "Bot web interface")
@RestController
@RequestMapping("/instances/{id}")
class BotUiController(private val botUi: BotUiService) {
    /**
     * Get the address of the bot's web interface, which has a port of its own. It works for a minute
     * and then lets this browser in.
     */
    @PostMapping("/ui-session")
    fun openSession(
        @PathVariable("id") instanceId: String,
        @AuthenticationPrincipal user: CurrentUser,
        request: HttpServletRequest,
    ) = UiSessionResponse(botUi.createLink(instanceId, user, request))

    @Hidden
    @GetMapping("/ui-login")
    fun logIn(
        @PathVariable("id") instanceId: String,
        @RequestParam ticket: String,
        request: HttpServletRequest,
    ): ResponseEntity<Unit> {
        val session = botUi.logIn(instanceId, ticket, request)
        val path = BotUiTarget.publicPath(request.contextPath, instanceId)
        val cookie = ResponseCookie.from(BotUiAccess.COOKIE_NAME, session.token)
            .path(path)
            .httpOnly(true)
            .sameSite(SAME_SITE_STRICT)
            .secure(request.isSecure)
            .build()
        return ResponseEntity.status(HttpStatus.FOUND)
            .location(URI("$path/${session.query}"))
            .header(HttpHeaders.SET_COOKIE, cookie.toString())
            .header("Referrer-Policy", "no-referrer")
            .cacheControl(CacheControl.noStore())
            .build()
    }

    /** The relative URLs of the pages need the trailing slash. */
    @Hidden
    @GetMapping("/ui")
    fun addTrailingSlash(request: HttpServletRequest): ResponseEntity<Unit> {
        val query = request.queryString?.let { "?$it" }.orEmpty()
        return ResponseEntity.status(HttpStatus.FOUND).location(URI("${request.requestURI}/$query")).build()
    }

    @Hidden
    @RequestMapping("/ui/**")
    fun forward(
        @PathVariable("id") instanceId: String,
        request: HttpServletRequest,
        response: HttpServletResponse,
    ) = try {
        botUi.forward(instanceId, request, response)
    } catch (e: BadGatewayException) {
        if (MediaType.TEXT_HTML_VALUE !in request.getHeader(HttpHeaders.ACCEPT).orEmpty()) throw e
        showWaitingPage(response, e.reason.orEmpty())
    }

    /** Bots need a moment to start their web interface. */
    private fun showWaitingPage(response: HttpServletResponse, reason: String) {
        response.status = HttpStatus.BAD_GATEWAY.value()
        response.setHeader("Refresh", RETRY_SECONDS.toString())
        response.contentType = "${MediaType.TEXT_HTML_VALUE};charset=UTF-8"
        response.writer.write(
            """
            <!doctype html>
            <html lang="en">
            <meta name="viewport" content="width=device-width">
            <meta name="color-scheme" content="dark light">
            <title>Waiting for the bot</title>
            <body style="font-family: system-ui; max-width: 32rem; margin: 20vh auto; padding: 0 1rem">
            <h1>Waiting for the bot</h1>
            <p>$reason. After a start this can take a minute, and this page keeps trying.</p>
            <p>If nothing changes, look at the bot's console in LootPanel.</p>
            """.trimIndent(),
        )
    }

    private companion object {
        const val RETRY_SECONDS = 2
        const val SAME_SITE_STRICT = "Strict"
    }
}

data class UiSessionResponse(val url: String)
