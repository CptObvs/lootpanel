package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.proxy.BotUiClient
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.util.unit.DataSize
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpRequest.BodyPublishers
import java.time.Duration

/** The API behind the web interface of TwitchDropsMiner. */
@Component
class DropsMinerClient(private val http: BotUiClient, private val json: JsonMapper) {
    /** Null if the miner does not tell, for example because its owner has set a password for its page. */
    fun get(instance: Instance, path: String, limit: DataSize): JsonNode? {
        val port = instance.port ?: return null
        val uri = URI("http://127.0.0.1:$port/api/$path")
        val method = HttpMethod.GET.name()
        val response = http.fetch(uri, method, HttpHeaders(), BodyPublishers.noBody(), TIMEOUT, limit.toBytes())
        if (response.statusCode() != HttpStatus.OK.value()) return null
        return try {
            json.readTree(response.body())
        } catch (_: JacksonException) {
            null
        }
    }

    private companion object {
        /** Short, because the bots are checked one after the other. */
        val TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}
