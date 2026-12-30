package io.github.cptobvs.lootpanel.notification

import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.BadRequestException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.json.JsonMapper
import java.security.GeneralSecurityException

@Service
class PushServiceImpl(
    private val subscriptions: PushSubscriptionRepository,
    private val client: PushClient,
    private val key: PushKey,
    private val json: JsonMapper,
) : PushService {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun publicKey() = key.publicKey

    @Transactional
    override fun subscribe(userId: String, request: PushSubscriptionRequest) {
        val subscription = PushSubscription(request.endpoint, request.publicKey, request.auth, request.language)
        try {
            val _ = PushEncryption.encrypt(ByteArray(0), subscription)
        } catch (_: GeneralSecurityException) {
            throw BadRequestException("The keys of the browser are not valid")
        }
        subscriptions.save(userId, subscription)
    }

    override fun unsubscribe(userId: String, endpoint: String) = subscriptions.delete(userId, endpoint)

    override fun isOn(userId: String) = subscriptions.findAll(userId).isNotEmpty()

    override fun send(userId: String, notification: Notification, path: String): Int =
        subscriptions.findAll(userId).count { send(userId, it, notification, path) }

    override fun sendTest(userId: String) {
        if (send(userId, TestNotification, "/notifications") ==
            0
        ) {
            throw BadGatewayException("No browser could be reached")
        }
    }

    private fun send(
        userId: String,
        subscription: PushSubscription,
        notification: Notification,
        path: String,
    ): Boolean {
        val text = when (subscription.language) {
            PushLanguage.DE -> notification.german
            PushLanguage.EN -> notification.text
        }
        val message = json.writeValueAsBytes(mapOf("text" to text.take(MAX_LENGTH), "path" to path))
        return when (client.send(subscription, message)) {
            PushResult.SENT -> {
                true
            }

            PushResult.GONE -> {
                subscriptions.delete(subscription.endpoint)
                false
            }

            // The address is secret: whoever knows it knows where to send messages.
            PushResult.FAILED -> {
                logger.warn("Could not notify a browser of user {}", userId)
                false
            }
        }
    }

    private companion object {
        /** An encrypted message may have 4 KB at most. */
        const val MAX_LENGTH = 800
    }
}
