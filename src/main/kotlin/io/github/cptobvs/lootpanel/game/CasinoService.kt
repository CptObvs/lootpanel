package io.github.cptobvs.lootpanel.game

/** Games against the house, for coins that nobody can buy. */
interface CasinoService {
    fun overview(userId: String): CasinoResponse

    /** Deletes wins after 30 days. */
    fun deleteOld()
}
