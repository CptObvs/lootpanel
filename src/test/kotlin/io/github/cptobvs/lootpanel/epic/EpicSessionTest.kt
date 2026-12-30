package io.github.cptobvs.lootpanel.epic

import com.jayway.jsonpath.JsonPath
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.math.BigInteger
import java.net.URI
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EpicSessionTest {
    @Test
    fun `proves that it has the key`() {
        // Also after it was stored.
        val key = LoginKey().let { LoginKey(it.private, it.public) }
        val parts = key.proof(URI("https://epic.test/token"), Instant.ofEpochSecond(5), "n1").split(".")
        val (header, claims) = parts.take(2).map { String(Base64.getUrlDecoder().decode(it)) }
        assertEquals("dpop+jwt", JsonPath.read(header, "$.typ"))
        val x = Base64.getUrlDecoder().decode(JsonPath.read<String>(header, "$.jwk.x"))
        val y = Base64.getUrlDecoder().decode(JsonPath.read<String>(header, "$.jwk.y"))
        assertEquals(listOf(32, 32), listOf(x.size, y.size))
        assertEquals("https://epic.test/token", JsonPath.read(claims, "$.htu"))
        assertEquals("n1", JsonPath.read(claims, "$.nonce"))
        assertEquals(5, JsonPath.read(claims, "$.iat"))
        val public = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(key.public))) as
            java.security.interfaces.ECPublicKey
        assertEquals(public.w.affineX, BigInteger(1, x))
        val isValid = Signature.getInstance("SHA256withECDSAinP1363Format").run {
            initVerify(public)
            update("${parts[0]}.${parts[1]}".toByteArray())
            verify(Base64.getUrlDecoder().decode(parts[2]))
        }
        assertTrue(isValid)
        assertThrows<IllegalArgumentException> { key.proof(URI("https://a.test"), Instant.EPOCH, "\"x") }
    }
}
