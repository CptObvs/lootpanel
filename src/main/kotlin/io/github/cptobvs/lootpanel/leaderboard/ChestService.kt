package io.github.cptobvs.lootpanel.leaderboard

interface ChestService {
    fun today(userId: String): ChestResponse

    /** Opens today's chest. Opening it again changes nothing. */
    fun open(userId: String): ChestResponse
}
