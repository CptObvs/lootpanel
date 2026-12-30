package io.github.cptobvs.lootpanel.epic

import io.github.cptobvs.lootpanel.bot.BotKeys
import io.github.cptobvs.lootpanel.notification.PushEncryption
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.net.URI
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.util.Base64
import java.util.HexFormat
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The key that Epic binds a login to. Every request for a token has to prove that the sender has it. */
class LoginKey(private val pair: KeyPair = PushEncryption.newKeyPair()) {
    constructor(private: String, public: String) : this(
        KeyPair(
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(public))),
            KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(private))),
        ),
    )

    val private: String get() = Base64.getEncoder().encodeToString(pair.private.encoded)
    val public: String get() = Base64.getEncoder().encodeToString(pair.public.encoded)

    /** A proof for one request, see RFC 9449. */
    fun proof(url: URI, now: Instant, nonce: String?): String {
        val point = PushEncryption.encodePoint(pair.public).drop(1).toByteArray()
        val (x, y) = point.toList().chunked(point.size / 2).map { PushEncryption.encode(it.toByteArray()) }
        val header = """{"typ":"dpop+jwt","alg":"ES256","jwk":{"kty":"EC","crv":"P-256","x":"$x","y":"$y"}}"""
        // Only the nonce comes from outside.
        require(nonce == null || NONCE.matches(nonce))
        val claims = """{"htm":"POST","htu":"$url","jti":"${randomText(JTI_BYTES)}","iat":${now.epochSecond}""" +
            (nonce?.let { ""","nonce":"$it"""" }.orEmpty()) + "}"
        val content = listOf(header, claims).joinToString(".") { PushEncryption.encode(it.toByteArray()) }
        val signature = Signature.getInstance("SHA256withECDSAinP1363Format").run {
            initSign(pair.private)
            update(content.toByteArray())
            sign()
        }
        return "$content.${PushEncryption.encode(signature)}"
    }

    private companion object {
        const val JTI_BYTES = 16
        val NONCE = Regex("[A-Za-z0-9._~+/=-]+")
    }
}

/** Random and safe in an address. */
fun randomText(bytes: Int): String = PushEncryption.encode(ByteArray(bytes).also(SecureRandom()::nextBytes))

/** Lets LootPanel act as a user at Epic, so it is only ever stored encrypted. */
data class EpicSession(
    val accessToken: String,
    val refreshToken: String,
    val privateKey: String,
    val publicKey: String,
) {
    fun key() = LoginKey(privateKey, publicKey)

    override fun toString() = "EpicSession"
}

/** Keeps the logins unreadable in the database and its backups. */
@Component
class EpicSessionCipher(private val keys: BotKeys, private val json: JsonMapper) {
    fun encrypt(userId: String, session: EpicSession): String {
        val nonce = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)
        val encrypted = cipher(Cipher.ENCRYPT_MODE, userId, nonce).doFinal(json.writeValueAsBytes(session))
        return Base64.getEncoder().encodeToString(nonce + encrypted)
    }

    /** Null if the secret of the server has changed meanwhile. */
    fun decrypt(userId: String, text: String): EpicSession? = try {
        val bytes = Base64.getDecoder().decode(text)
        val nonce = bytes.copyOf(NONCE_BYTES)
        val content = cipher(Cipher.DECRYPT_MODE, userId, nonce).doFinal(bytes, NONCE_BYTES, bytes.size - NONCE_BYTES)
        json.readValue<EpicSession>(content)
    } catch (_: GeneralSecurityException) {
        null
    }

    private fun cipher(mode: Int, userId: String, nonce: ByteArray): Cipher {
        val key = SecretKeySpec(HexFormat.of().parseHex(keys.keyFor("epic:$userId")), "AES")
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(TAG_BITS, nonce)) }
    }

    private companion object {
        const val NONCE_BYTES = 12
        const val TAG_BITS = 128
    }
}
