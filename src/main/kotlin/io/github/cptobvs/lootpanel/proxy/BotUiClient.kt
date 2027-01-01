package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.GatewayTimeoutException
import io.github.cptobvs.lootpanel.instance.Instance
import org.springframework.beans.factory.DisposableBean
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublisher
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.HttpTimeoutException
import java.net.http.WebSocket
import java.time.Duration
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Connections to the bots on this machine. */
@Component
class BotUiClient(private val json: JsonMapper) : DisposableBean {
    private val http: HttpClient = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1)
        .followRedirects(HttpClient.Redirect.NEVER)
        // The bots are local, even if the panel reaches the internet through a proxy.
        .proxy(HttpClient.Builder.NO_PROXY)
        .connectTimeout(CONNECT_TIMEOUT)
        // Allows listeners to block until a slow browser has taken their data.
        .executor(Executors.newVirtualThreadPerTaskExecutor())
        .build()

    /** The timeout only covers the wait for the headers: a response may stream its body for hours. */
    fun send(uri: URI, method: String, headers: HttpHeaders, body: BodyPublisher): HttpResponse<InputStream> {
        val request = HttpRequest.newBuilder(uri).method(method, body).timeout(RESPONSE_TIMEOUT)
        headers.forEach { name, values -> values.forEach { request.header(name, it) } }
        return translateBotErrors { http.send(request.build(), BodyHandlers.ofInputStream()) }
    }

    /** For short answers: the timeout and the limit cover the whole response, because bots are not trusted. */
    fun fetch(
        uri: URI,
        method: String,
        headers: HttpHeaders,
        body: BodyPublisher,
        timeout: Duration,
        maxBytes: Long,
    ): HttpResponse<ByteArray> {
        val request = HttpRequest.newBuilder(uri).method(method, body)
        headers.forEach { name, values -> values.forEach { request.header(name, it) } }
        val response = http.sendAsync(request.build(), BodyHandlers.limiting(BodyHandlers.ofByteArray(), maxBytes))
        return translateBotErrors {
            try {
                response.get(timeout.toMillis(), TimeUnit.MILLISECONDS)
            } catch (_: TimeoutException) {
                response.cancel(true)
                throw HttpTimeoutException("No complete answer")
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            }
        }
    }

    /** Asks the API of a bot, with [content] as JSON. Null if the bot refuses or answers something else. */
    fun fetchJson(
        instance: Instance,
        path: String,
        timeout: Duration,
        maxBytes: Long,
        method: HttpMethod = HttpMethod.GET,
        content: Any? = null,
        headers: HttpHeaders = HttpHeaders(),
    ): JsonNode? {
        val port = instance.port ?: throw ConflictException("The bot is not running")
        headers.contentType = MediaType.APPLICATION_JSON
        val body = content?.let { BodyPublishers.ofString(json.writeValueAsString(it)) } ?: BodyPublishers.noBody()
        val response = fetch(URI("http://127.0.0.1:$port$path"), method.name(), headers, body, timeout, maxBytes)
        if (response.statusCode() != HttpStatus.OK.value()) return null
        return try {
            json.readTree(response.body())
        } catch (_: JacksonException) {
            null
        }
    }

    fun openWebSocket(
        uri: URI,
        headers: HttpHeaders,
        subprotocols: List<String>,
        listener: WebSocket.Listener,
    ): WebSocket {
        val builder = http.newWebSocketBuilder().connectTimeout(RESPONSE_TIMEOUT)
        headers.forEach { name, values -> values.forEach { builder.header(name, it) } }
        if (subprotocols.isNotEmpty()) {
            builder.subprotocols(subprotocols.first(), *subprotocols.drop(1).toTypedArray())
        }
        return translateBotErrors {
            try {
                builder.buildAsync(uri, listener).get()
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            }
        }
    }

    /** Closing the client normally would wait for all open streams. */
    override fun destroy() = http.shutdownNow()

    private companion object {
        val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(5)
        val RESPONSE_TIMEOUT: Duration = Duration.ofSeconds(30)
    }
}

inline fun <T> translateBotErrors(action: () -> T): T = try {
    action()
} catch (_: HttpTimeoutException) {
    throw GatewayTimeoutException("The bot did not answer in time")
} catch (_: IOException) {
    throw BadGatewayException("The bot's web interface is not reachable")
}
