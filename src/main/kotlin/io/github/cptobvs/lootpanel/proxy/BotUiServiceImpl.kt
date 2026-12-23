package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.UnauthorizedException
import io.github.cptobvs.lootpanel.security.TokenService
import io.github.cptobvs.lootpanel.user.CurrentUser
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder
import java.io.InputStream
import java.net.http.HttpRequest.BodyPublisher
import java.net.http.HttpRequest.BodyPublishers

@Service
class BotUiServiceImpl(
    private val access: BotUiAccess,
    private val locator: BotUiLocator,
    private val tokens: TokenService,
    private val client: BotUiClient,
    private val properties: BotUiProperties,
) : BotUiService {
    override fun createLink(instanceId: String, user: CurrentUser, request: HttpServletRequest): String {
        locator.requirePort(instanceId, user)
        val port = properties.port
            ?: throw ConflictException("Bots cannot be opened yet: BOT_UI_PORT is missing in the .env of the server")
        return UriComponentsBuilder.newInstance().scheme(request.scheme).host(request.serverName).port(port)
            .path(request.contextPath).path("/instances/{id}/ui-login")
            .queryParam("ticket", tokens.createUiTicket(user.id, instanceId))
            .build(instanceId).toString()
    }

    override fun logIn(instanceId: String, ticket: String, request: HttpServletRequest): BotUiSession {
        access.requireOwnPort(request)
        val user = tokens.verifyUiTicket(ticket, instanceId) ?: throw UnauthorizedException(BotUiAccess.EXPIRED)
        locator.requirePort(instanceId, user)
        return BotUiSession(tokens.createUiToken(user.id, instanceId), locator.queryOf(instanceId, user))
    }

    override fun forward(instanceId: String, request: HttpServletRequest, response: HttpServletResponse) {
        val target = access.authorize(instanceId, request)
        RequestBodyStream(request.inputStream).use { body ->
            val botResponse = client.send(
                target.httpUri,
                request.method,
                headersForBot(request, target),
                bodyPublisher(request, body),
            )
            botResponse.body().use { BotResponseWriter(target, request.isSecure).write(botResponse, response) }
        }
    }

    private fun bodyPublisher(request: HttpServletRequest, body: InputStream): BodyPublisher = when {
        request.contentLengthLong > 0 -> {
            BodyPublishers.fromPublisher(BodyPublishers.ofInputStream { body }, request.contentLengthLong)
        }

        request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null -> {
            BodyPublishers.ofInputStream { body }
        }

        else -> {
            BodyPublishers.noBody()
        }
    }
}
