package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.security.TokenService
import io.github.cptobvs.lootpanel.user.CurrentUser
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Service
import java.io.InputStream
import java.net.http.HttpRequest.BodyPublisher
import java.net.http.HttpRequest.BodyPublishers

@Service
class BotUiServiceImpl(
    private val access: BotUiAccess,
    private val locator: BotUiLocator,
    private val tokens: TokenService,
    private val client: BotUiClient,
) : BotUiService {
    override fun createSession(instanceId: String, user: CurrentUser): String {
        locator.requirePort(instanceId, user)
        return tokens.createUiToken(user.id, instanceId)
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
