package io.github.cptobvs.lootpanel.notification

import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KDF
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.HKDFParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Encrypts messages so that only the browser can read them, not the service in between: RFC 8291 and RFC 8188. */
object PushEncryption {
    private const val CURVE = "secp256r1"
    private const val COORDINATE_BYTES = 32
    private const val UNCOMPRESSED: Byte = 4
    private const val SALT_BYTES = 16
    private const val KEY_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private const val RECORD_BYTES = 4096
    private const val LAST_RECORD: Byte = 2

    private val curve: ECParameterSpec = AlgorithmParameters.getInstance("EC")
        .apply { init(ECGenParameterSpec(CURVE)) }
        .getParameterSpec(ECParameterSpec::class.java)

    fun newKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec(CURVE)) }.generateKeyPair()

    /** Fails with a GeneralSecurityException if the browser's keys are not valid. The other parameters are for tests. */
    fun encrypt(
        message: ByteArray,
        subscription: PushSubscription,
        sender: KeyPair = newKeyPair(),
        salt: ByteArray = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes),
    ): ByteArray {
        val receiverKey = decode(subscription.publicKey)
        val senderKey = encodePoint(sender.public)
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(sender.private)
            doPhase(decodePoint(receiverKey), true)
            generateSecret()
        }
        val secret = derive(
            decode(subscription.auth),
            shared,
            "WebPush: info\u0000".toByteArray() + receiverKey + senderKey,
            COORDINATE_BYTES,
        )
        val key = derive(salt, secret, "Content-Encoding: aes128gcm\u0000".toByteArray(), KEY_BYTES)
        val nonce = derive(salt, secret, "Content-Encoding: nonce\u0000".toByteArray(), NONCE_BYTES)
        val encrypted = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            doFinal(message + LAST_RECORD)
        }
        return ByteBuffer.allocate(SALT_BYTES + Int.SIZE_BYTES + 1 + senderKey.size + encrypted.size)
            .put(salt).putInt(RECORD_BYTES).put(senderKey.size.toByte()).put(senderKey).put(encrypted)
            .array()
    }

    private fun derive(salt: ByteArray, input: ByteArray, info: ByteArray, bytes: Int): ByteArray =
        KDF.getInstance("HKDF-SHA256")
            .deriveData(HKDFParameterSpec.ofExtract().addIKM(input).addSalt(salt).thenExpand(info, bytes))

    /** Both coordinates in full length, as browsers expect it. */
    fun encodePoint(key: PublicKey): ByteArray {
        val point = (key as ECPublicKey).w
        return byteArrayOf(UNCOMPRESSED) + coordinate(point.affineX) + coordinate(point.affineY)
    }

    private fun coordinate(number: BigInteger): ByteArray {
        val bytes = number.toByteArray().takeLast(COORDINATE_BYTES).toByteArray()
        return ByteArray(COORDINATE_BYTES - bytes.size) + bytes
    }

    fun decodePoint(bytes: ByteArray): PublicKey {
        val x = BigInteger(1, bytes.copyOfRange(1, 1 + COORDINATE_BYTES))
        val y = BigInteger(1, bytes.copyOfRange(1 + COORDINATE_BYTES, 1 + 2 * COORDINATE_BYTES))
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), curve))
    }

    /** A web token (JWT) from the JSON of its two parts, signed with ES256. */
    fun signToken(header: String, claims: String, key: PrivateKey): String {
        val content = listOf(header, claims).joinToString(".") { encode(it.toByteArray()) }
        val signature = Signature.getInstance("SHA256withECDSAinP1363Format").run {
            initSign(key)
            update(content.toByteArray())
            sign()
        }
        return "$content.${encode(signature)}"
    }

    fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private fun decode(text: String): ByteArray = Base64.getUrlDecoder().decode(text)
}
