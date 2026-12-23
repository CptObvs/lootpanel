package io.github.cptobvs.lootpanel.common

import java.security.SecureRandom

/** Random texts for passwords and invite codes, without characters that look alike. */
object PasswordGenerator {
    private const val LENGTH = 16
    private const val UPPERCASE_AND_DIGITS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val LOWERCASE = "abcdefghijkmnpqrstuvwxyz"
    private val random = SecureRandom()

    fun generate(): String = generate(UPPERCASE_AND_DIGITS + LOWERCASE)

    fun generateCode(): String = generate(UPPERCASE_AND_DIGITS)

    private fun generate(alphabet: String) = String(CharArray(LENGTH) { alphabet[random.nextInt(alphabet.length)] })
}
