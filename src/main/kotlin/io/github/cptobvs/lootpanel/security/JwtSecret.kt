package io.github.cptobvs.lootpanel.security

import io.github.cptobvs.lootpanel.common.writePrivateText
import io.github.cptobvs.lootpanel.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.nio.file.Path
import java.security.SecureRandom
import java.util.HexFormat
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.io.path.exists
import kotlin.io.path.readText

/** Key that signs the login tokens. Without a configured one, a random key is kept in the data folder. */
@Component
class JwtSecret(properties: AppProperties) {
    private val logger = LoggerFactory.getLogger(javaClass)

    final val key: SecretKey

    init {
        val configured = properties.security.jwtSecret
        if (configured == PUBLIC_DEFAULT) {
            logger.warn("Ignoring JWT_SECRET: it is the public example value. All users have to log in again.")
        }
        val secret = configured.takeUnless { it.isEmpty() || it == PUBLIC_DEFAULT }
            ?: loadOrCreate(properties.dataDir.resolve("jwt-secret"))
        val bytes = secret.toByteArray()
        check(bytes.size >= MIN_BYTES) { "JWT_SECRET needs at least $MIN_BYTES characters. Remove it to generate one." }
        key = SecretKeySpec(bytes, "HmacSHA256")
    }

    private fun loadOrCreate(file: Path): String {
        if (!file.exists()) {
            file.writePrivateText(HexFormat.of().formatHex(ByteArray(MIN_BYTES).also(SecureRandom()::nextBytes)))
        }
        return file.readText().trim()
    }

    private companion object {
        const val MIN_BYTES = 32

        /** Default of the former Python backend: anyone can forge logins with it. */
        const val PUBLIC_DEFAULT = "change-me-in-production-use-a-random-64-char-string"
    }
}
