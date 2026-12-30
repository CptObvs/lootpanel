package io.github.cptobvs.lootpanel.mine

/** The treasure mine, a game to click and wait. Every answer contains the work of the helpers until now. */
interface MineService {
    /** @param hits those since the last call, 0 to only look */
    fun dig(userId: String, hits: Int): MineResponse

    fun hire(userId: String, helper: MineHelper, count: Int): MineResponse

    fun buyTool(userId: String): MineResponse

    fun buyPerk(userId: String, perk: MinePerk): MineResponse

    fun catchDrop(userId: String): MineResponse

    /** Leaves everything behind for stars. */
    fun moveOn(userId: String): MineResponse
}
