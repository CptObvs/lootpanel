package io.github.cptobvs.lootpanel.game

/** Games against the house, for coins that nobody can buy. */
interface CasinoService {
    fun overview(userId: String): CasinoResponse

    fun spin(userId: String, bets: List<RouletteBet>): RouletteResponse

    fun deal(userId: String, bet: Long): BlackjackResponse

    fun hit(userId: String): BlackjackResponse

    fun stand(userId: String): BlackjackResponse

    fun double(userId: String): BlackjackResponse

    /** Deletes wins after 30 days. */
    fun deleteOld()
}
