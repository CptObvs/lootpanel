package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.proxy.BotUiClient
import org.springframework.http.HttpMethod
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

    /** Whether the miner has accepted it. */
    fun post(instance: Instance, path: String, content: Any? = null): Boolean =
        http.fetchJson(instance, "/api/$path", TIMEOUT, MAX_ANSWER.toBytes(), HttpMethod.POST, content)
            ?.path("success")?.asBoolean(false) == true

    companion object {
        /** All campaigns of Twitch with all their rewards. */
        val ALL_CAMPAIGNS: DataSize = DataSize.ofMegabytes(8)
        private val MAX_ANSWER: DataSize = DataSize.ofKilobytes(64)

        /** Short, because the bots are checked one after the other. */
        private val TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}
