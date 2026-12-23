package io.github.cptobvs.lootpanel.proxy

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpHeaders

/** Belong to a single connection instead of the message. */
val HOP_BY_HOP_HEADERS = setOf(
    "connection",
    "keep-alive",
    "proxy-authenticate",
    "proxy-authorization",
    "te",
    "trailer",
    "trailers",
    "transfer-encoding",
    "upgrade",
)

/** Set by the HTTP client itself. */
private val CLIENT_HEADERS = setOf("host", "content-length", "expect", "accept-encoding")

/** Credentials of the panel and addresses the bot must not see. */
private val PRIVATE_HEADERS = setOf("authorization", "cookie", "origin", "forwarded")

private val WITHHELD_HEADERS = HOP_BY_HOP_HEADERS + CLIENT_HEADERS + PRIVATE_HEADERS
private val WITHHELD_PREFIXES = listOf("x-forwarded-", "sec-websocket-")

/** The only cookie that belongs to a bot: the login of TwitchDropsMiner. */
private const val BOT_SESSION_COOKIE = "tdm_session"

/** Responses have to be readable to rewrite them, and compression gains nothing on the same machine. */
private const val UNCOMPRESSED = "identity"

fun headersForBot(request: HttpServletRequest, target: BotUiTarget) = HttpHeaders().apply {
    request.headerNames.asSequence().filterNot(::isWithheld).forEach { name ->
        addAll(name, request.getHeaders(name).toList())
    }
    set(HttpHeaders.ACCEPT_ENCODING, UNCOMPRESSED)
    // Bots compare it with their own address. BotUiAccess has checked the original.
    if (request.getHeader(HttpHeaders.ORIGIN) != null) set(HttpHeaders.ORIGIN, target.origin)
    request.cookies.orEmpty().firstOrNull { it.name == BOT_SESSION_COOKIE }
        ?.let { set(HttpHeaders.COOKIE, "${it.name}=${it.value}") }
}

private fun isWithheld(header: String): Boolean {
    val name = header.lowercase()
    return name in WITHHELD_HEADERS || WITHHELD_PREFIXES.any(name::startsWith)
}
