package io.github.cptobvs.lootpanel.game

interface AcidMineService {
    fun find(userId: String): AcidMineResponse

    /** Only for those who have hardly any coins left. */
    fun enter(userId: String): AcidMineResponse

    /** Pays at once if there is acid under the stone, or nothing left to find. */
    fun turn(userId: String, stone: Int): AcidMineResponse

    fun leave(userId: String): AcidMineResponse
}
