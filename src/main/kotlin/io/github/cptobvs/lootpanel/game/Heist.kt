package io.github.cptobvs.lootpanel.game

import java.security.SecureRandom

/**
 * @property values what each chest is worth, known to both players
 * @property bots how many bots a player, by user id, has sent to each chest
 */
data class HeistState(val values: List<Int>, val bots: Map<String, List<Int>> = emptyMap())

/** Both players spread their bots over the chests in secret. Whoever sends more to a chest gets it. */
object Heist {
    const val BOTS = 10
    const val CHESTS = 5
    private val random = SecureRandom()

    fun start() = HeistState((1..CHESTS).shuffled(random))

    fun isValid(bots: List<Int>) = bots.size == CHESTS && bots.all { it in 0..BOTS } && bots.sum() == BOTS

    /** What [mine] wins against [theirs]. Nobody gets a chest with as many bots on both sides. */
    fun score(values: List<Int>, mine: List<Int>, theirs: List<Int>) =
        values.indices.filter { mine[it] > theirs[it] }.sumOf { values[it] }
}
