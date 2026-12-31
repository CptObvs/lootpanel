package io.github.cptobvs.lootpanel.game

/**
 * Roulette that all users play together. The first bet opens a round, which ends after a minute, or as soon as all
 * who have bet are ready. So whoever is alone never has to wait.
 */
interface RouletteService {
    fun table(): RouletteTable

    /** Replaces the bets of the user in this round. */
    fun bet(userId: String, request: RouletteRequest): RouletteTable

    /** Shows the others at the table a picture for a moment. */
    fun react(userId: String, reaction: Reaction)

    fun spinWhenDue()
}
