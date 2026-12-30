package io.github.cptobvs.lootpanel.notification

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.eventually
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpMethod
import java.math.BigInteger
import java.net.URI
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPair
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPrivateKeySpec
import java.util.Base64
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PushTest : IntegrationTest() {
    @Autowired private lateinit var events: ApplicationEventPublisher

    @Autowired private lateinit var key: PushKey

    private fun subscription(endpoint: String, publicKey: String = RECEIVER, language: String = "de") =
        """{"endpoint": "$endpoint", "public_key": "$publicKey", "auth": "$AUTH", "language": "$language"}"""

    @Test
    fun `sends notifications to the browsers of a user in their language`() {
        val alice = createUser("alice")
        val bob = createUser("bob")
        put("/account/push/subscription", alice, subscription("$FCM/a")).andExpect { status { isNoContent() } }
        put("/account/push/subscription", alice, subscription("$FCM/b", language = "en"))
        put("/account/push/subscription", bob, subscription("$FCM/c"))
        events.publishEvent(UserNotification(alice.id, GamesClaimed(listOf("Tetris")), "bot-1"))
        eventually {
            assertEquals(
                setOf(
                    """{"text":"🎁 Abgeholt: Tetris","path":"/instances/bot-1"}""",
                    """{"text":"🎁 Claimed: Tetris","path":"/instances/bot-1"}""",
                ),
                push.messages.toSet(),
            )
        }

        // Others cannot turn it off. Whoever logs in to the same browser takes it over.
        call(HttpMethod.DELETE, "/account/push/subscription", bob, """{"endpoint": "$FCM/a"}""")
            .andExpect { status { isNoContent() } }
        put("/account/push/subscription", bob, subscription("$FCM/b"))
        push.messages.clear()
        post("/account/push/test", alice).andExpect { status { isNoContent() } }
        assertEquals(1, push.messages.size)

        push.result = PushResult.GONE
        post("/account/push/test", alice).andExpect { status { isBadGateway() } }
        push.reset()
        post("/account/push/test", alice).andExpect { status { isBadGateway() } }
        assertTrue(push.messages.isEmpty())
    }

    @Test
    fun `leaves out what a user has turned off`() {
        val alice = createUser("alice")
        put("/account/push/subscription", alice, subscription("$FCM/a"))
        get("/account/notifications", alice).andExpect { jsonPath("$.muted.length()") { value(0) } }
        put("/account/notifications", alice, """{"muted": ["games", "logins"]}""")
            .andExpect { status { isNoContent() } }
        get("/account/notifications", alice).andExpect { jsonPath("$.muted[0]") { value("games") } }

        events.publishEvent(UserNotification(alice.id, GamesClaimed(listOf("Tetris")), "bot-1"))
        events.publishEvent(UserNotification(alice.id, DropsClaimed(listOf("Skin")), "bot-1"))
        eventually { assertContains(push.messages.single(), "Skin") }
        put("/account/notifications", alice, """{"muted": ["unknown"]}""").andExpect { status { isBadRequest() } }
        get("/account/notifications", null).andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `a new password ends the notifications on all devices`() {
        val alice = createUser("alice")
        put("/account/push/subscription", alice, subscription("$FCM/a"))
        val change = """{"current_password": "$PASSWORD", "new_password": "new password"}"""
        post("/auth/change-password", alice, change).andExpect { status { isOk() } }
        post("/account/push/test", users.findById(alice.id).orElseThrow()).andExpect { status { isBadGateway() } }
        assertTrue(push.messages.isEmpty())
    }

    @Test
    fun `accepts only the services of browsers and valid keys`() {
        val user = createUser("alice")
        listOf(
            "http://fcm.googleapis.com/a",
            "https://example.org/a",
            "https://fcm.googleapis.com.example.org/a",
            "https://fcm.googleapis.com@example.org/a",
            "https://fcm.googleapis.com:8000/a",
            "https://example.org/x.push.apple.com/a",
        ).forEach {
            put("/account/push/subscription", user, subscription(it)).andExpect { status { is4xxClientError() } }
        }
        put("/account/push/subscription", user, subscription("$FCM/a", publicKey = "B".repeat(87)))
            .andExpect { status { isBadRequest() } }
        listOf("updates.push.services.mozilla.com", "wns2-am3p.notify.windows.com", "web.push.apple.com").forEach {
            put("/account/push/subscription", user, subscription("https://$it/a?token=b%2b"))
                .andExpect { status { isNoContent() } }
        }
        put("/account/push/subscription", null, subscription("$FCM/a")).andExpect { status { isUnauthorized() } }
    }

    /** The example in appendix A of the RFC. */
    @Test
    fun `encrypts as in RFC 8291`() {
        val curve = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(ECParameterSpec::class.java)
        val private = KeyFactory.getInstance("EC").generatePrivate(
            ECPrivateKeySpec(BigInteger(1, decode("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw")), curve),
        )
        val sender = "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8"
        val encrypted = PushEncryption.encrypt(
            "When I grow up, I want to be a watermelon".toByteArray(),
            PushSubscription("$FCM/a", RECEIVER, AUTH, PushLanguage.EN),
            KeyPair(PushEncryption.decodePoint(decode(sender)), private),
            decode("DGv6ra1nlYgDCS1FRnbzlw"),
        )
        assertEquals(
            "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8w" +
                "EqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN",
            PushEncryption.encode(encrypted),
        )
    }

    @Test
    fun `signs messages with the key that browsers know`() {
        val authorization = key.authorization(URI.create("$FCM/a"))
        val (header, claims, signature) =
            authorization.removePrefix("vapid t=").substringBefore(", k=").split(".")
        assertContains(decode(claims).decodeToString(), "\"aud\":\"https://fcm.googleapis.com\"")
        val isValid = Signature.getInstance("SHA256withECDSAinP1363Format").run {
            initVerify(PushEncryption.decodePoint(decode(key.publicKey)))
            update("$header.$claims".toByteArray())
            verify(decode(signature))
        }
        assertTrue(isValid)
        // Loaded from the file, as after a restart.
        assertEquals(key.publicKey, PushKey(properties, java.time.Clock.systemUTC()).publicKey)
    }

    private fun decode(text: String) = Base64.getUrlDecoder().decode(text)

    private companion object {
        const val FCM = "https://fcm.googleapis.com/fcm/send"
        const val RECEIVER = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4"
        const val AUTH = "BTBZMqHH6r4Tts7J_aSIgg"
    }
}
