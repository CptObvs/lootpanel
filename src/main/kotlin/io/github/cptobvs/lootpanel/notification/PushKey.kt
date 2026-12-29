package io.github.cptobvs.lootpanel.notification

import io.github.cptobvs.lootpanel.common.writePrivateText
import io.github.cptobvs.lootpanel.config.AppProperties
import org.springframework.stereotype.Component
import java.net.URI
import java.security.KeyFactory
import java.security.KeyPair
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.time.Clock
import java.time.Duration
import java.util.Base64
import kotlin.io.path.exists
import kotlin.io.path.readLines

/** Proves that messages come from this server, see RFC 8292. Browsers have to subscribe again if the key is lost. */
@Component
class PushKey(properties: AppProperties, private val clock: Clock) {
    private val file = properties.dataDir.resolve("push-key")
    private val pair: KeyPair by lazy { if (file.exists()) load() else create() }

    val publicKey: String get() = PushEncryption.encode(PushEncryption.encodePoint(pair.public))

    fun authorization(endpoint: URI): String {
        val claims = """{"aud":"${endpoint.scheme}://${endpoint.host}",""" +
            """"exp":${(clock.instant() + LIFETIME).epochSecond},"sub":"$CONTACT"}"""
        val content = "${encode("""{"typ":"JWT","alg":"ES256"}""")}.${encode(claims)}"
        val signature = Signature.getInstance("SHA256withECDSAinP1363Format").run {
            initSign(pair.private)
            update(content.toByteArray())
            sign()
        }
        return "vapid t=$content.${PushEncryption.encode(signature)}, k=$publicKey"
    }

    private fun encode(text: String) = PushEncryption.encode(text.toByteArray())

    private fun load(): KeyPair {
        val (private, public) = file.readLines().map(Base64.getDecoder()::decode)
        val factory = KeyFactory.getInstance("EC")
        return KeyPair(
            factory.generatePublic(X509EncodedKeySpec(public)),
            factory.generatePrivate(PKCS8EncodedKeySpec(private)),
        )
    }

    private fun create() = PushEncryption.newKeyPair().also { pair ->
        file.writePrivateText(
            listOf(pair.private, pair.public).joinToString("\n") { Base64.getEncoder().encodeToString(it.encoded) },
        )
    }

    private companion object {
        /** At most a day is allowed. */
        val LIFETIME: Duration = Duration.ofHours(12)

        /** Has to be there, but nobody should learn from it whose server this is. */
        const val CONTACT = "https://lootpanel.example"
    }
}
