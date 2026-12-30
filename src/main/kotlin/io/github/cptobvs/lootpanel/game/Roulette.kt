package io.github.cptobvs.lootpanel.game

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import java.security.SecureRandom

/** @property payout how many times the bet is won on top of the bet itself */
enum class RouletteField(
    @get:JsonValue override val value: String,
    val payout: Int,
) : NamedValue {
    /** One number from 0 to 36. */
    NUMBER("number", 35),

    /** The first, second or third twelve numbers. */
    DOZEN("dozen", 2),
    RED("red", 1),
    BLACK("black", 1),
    EVEN("even", 1),
    ODD("odd", 1),
    LOW("low", 1),
    HIGH("high", 1),
}

/** European roulette with a single zero, which only wins as a number. */
object Roulette {
    const val HIGHEST = 36
    private const val DOZEN = 12
    private const val HALF = 18
    private val RED = setOf(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)
    private val random = SecureRandom()

    fun spin() = random.nextInt(HIGHEST + 1)

    /** @param pick the number, or which dozen from 1 to 3. Null for all other fields. */
    fun isValid(field: RouletteField, pick: Int?) = when (field) {
        RouletteField.NUMBER -> pick in 0..HIGHEST
        RouletteField.DOZEN -> pick in 1..HIGHEST / DOZEN
        else -> pick == null
    }

    fun wins(field: RouletteField, pick: Int?, number: Int): Boolean = when (field) {
        RouletteField.NUMBER -> number == pick
        RouletteField.DOZEN -> number > 0 && (number - 1) / DOZEN + 1 == pick
        RouletteField.RED -> number in RED
        RouletteField.BLACK -> number > 0 && number !in RED
        RouletteField.EVEN -> number > 0 && number % 2 == 0
        RouletteField.ODD -> number % 2 == 1
        RouletteField.LOW -> number in 1..HALF
        RouletteField.HIGH -> number > HALF
    }
}
