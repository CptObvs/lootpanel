package io.github.cptobvs.lootpanel.notification

import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import java.net.URI
import java.time.Duration

enum class PushResult {
    SENT,

    /** The user has turned the notifications off in the browser. */
    GONE,
    FAILED,
}

interface PushClient {
    fun send(subscription: PushSubscription, message: ByteArray): PushResult
}

@Component
class WebPushClient(private val key: PushKey, builder: RestClient.Builder) : PushClient {
    private val http = builder.build()

    override fun send(subscription: PushSubscription, message: ByteArray): PushResult = try {
        val endpoint = URI.create(subscription.endpoint)
        val status = http.post()
            .uri(endpoint)
            .header(HttpHeaders.AUTHORIZATION, key.authorization(endpoint))
            .header(HttpHeaders.CONTENT_ENCODING, "aes128gcm")
            .header("TTL", KEEP.toSeconds().toString())
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .body(PushEncryption.encrypt(message, subscription))
            .exchange { _, response -> response.statusCode }
        when {
            status.is2xxSuccessful -> PushResult.SENT
            status.value() in GONE -> PushResult.GONE
            else -> PushResult.FAILED
        }
    } catch (_: RestClientException) {
        PushResult.FAILED // The exception contains the secret address, so it must not be logged.
    }

    private companion object {
        /** How long a message waits for a device that is switched off. */
        val KEEP: Duration = Duration.ofDays(1)
        val GONE = setOf(404, 410)
    }
}
