package io.github.cptobvs.lootpanel.game

/** Games against the house, for coins that nobody can buy. */
interface CasinoService {
    fun overview(userId: String): CasinoResponse

    /** Shows everybody at a table a picture for a moment. */
    fun react(userId: String, request: TableReactionRequest)

    /** Deletes wins after 30 days. */
    fun deleteOld()
}
