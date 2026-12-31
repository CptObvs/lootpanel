package io.github.cptobvs.lootpanel.game

/**
 * Blackjack that all users play at one table. Whoever is alone never waits: the cards come at once. After a round
 * with others, the next one waits a moment for them.
 */
interface BlackjackService {
    fun table(): BlackjackTable

    /** Takes a seat for the next round. */
    fun bet(userId: String, bet: Long): BlackjackTable

    fun hit(userId: String): BlackjackTable

    fun stand(userId: String): BlackjackTable

    /** One more card for twice the bet. */
    fun double(userId: String): BlackjackTable

    fun goOnWhenDue()
}
