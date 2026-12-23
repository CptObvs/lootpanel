package io.github.cptobvs.lootpanel.notification

import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException

interface DiscordClient {
    /** Returns whether Discord accepted the message. */
    fun send(webhookUrl: String, text: String): Boolean
}

@Component
class WebhookDiscordClient(builder: RestClient.Builder) : DiscordClient {
    private val http = builder.build()

    override fun send(webhookUrl: String, text: String): Boolean = try {
        http.post()
            .uri(webhookUrl)
            .contentType(MediaType.APPLICATION_JSON)
            .body(Message(text.take(MAX_LENGTH)))
            .retrieve()
            .toBodilessEntity()
            .statusCode
            .is2xxSuccessful
    } catch (_: RestClientException) {
        false // The exception contains the secret URL, so it must not be logged.
    }

    /** Game titles come from outside, so they must not mention anyone. */
    private data class Message(val content: String, val allowedMentions: AllowedMentions = AllowedMentions())

    private data class AllowedMentions(val parse: List<String> = emptyList())

    private companion object {
        const val MAX_LENGTH = 2000
    }
}
