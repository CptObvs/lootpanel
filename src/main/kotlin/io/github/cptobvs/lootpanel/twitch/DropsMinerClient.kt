package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.proxy.BotUiClient
import org.springframework.stereotype.Component
import org.springframework.util.unit.DataSize
import tools.jackson.databind.JsonNode
import java.time.Duration

/** The API behind the web interface of TwitchDropsMiner. */
@Component
class DropsMinerClient(private val http: BotUiClient) {
    /** Null if the miner does not tell, for example because its owner has set a password for its page. */
    fun get(instance: Instance, path: String, limit: DataSize): JsonNode? =
        if (instance.port == null) null else http.fetchJson(instance, "/api/$path", TIMEOUT, limit.toBytes())

    private companion object {
        /** Short, because the bots are checked one after the other. */
        val TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}
