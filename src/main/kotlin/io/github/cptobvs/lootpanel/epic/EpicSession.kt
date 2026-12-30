package io.github.cptobvs.lootpanel.epic

import io.github.cptobvs.lootpanel.notification.PushEncryption
import java.net.URI
import java.security.KeyFactory
import java.security.KeyPair
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.util.Base64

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
