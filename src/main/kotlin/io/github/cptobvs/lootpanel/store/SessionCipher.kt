package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.bot.BotKeys
import io.github.cptobvs.lootpanel.bot.GameStore
import org.springframework.stereotype.Component
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import java.util.HexFormat
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Keeps the logins unreadable in the database and its backups. */
@Component
class SessionCipher(private val keys: BotKeys) {
    fun encrypt(store: GameStore, userId: String, session: String): String {
        val nonce = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)
        val encrypted = cipher(Cipher.ENCRYPT_MODE, store, userId, nonce).doFinal(session.toByteArray())
        return Base64.getEncoder().encodeToString(nonce + encrypted)
    }

    /** Null if the secret of the server has changed meanwhile. */
    fun decrypt(store: GameStore, userId: String, text: String): String? = try {
        val bytes = Base64.getDecoder().decode(text)
        val nonce = bytes.copyOf(NONCE_BYTES)
        val content = cipher(Cipher.DECRYPT_MODE, store, userId, nonce)
            .doFinal(bytes, NONCE_BYTES, bytes.size - NONCE_BYTES)
        String(content)
    } catch (_: GeneralSecurityException) {
        null
    }

    private fun cipher(mode: Int, store: GameStore, userId: String, nonce: ByteArray): Cipher {
        val key = SecretKeySpec(HexFormat.of().parseHex(keys.keyFor("${store.value}:$userId")), "AES")
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(TAG_BITS, nonce)) }
    }

    private companion object {
        const val NONCE_BYTES = 12
        const val TAG_BITS = 128
    }
}
