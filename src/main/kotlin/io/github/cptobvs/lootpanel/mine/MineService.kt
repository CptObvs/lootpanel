package io.github.cptobvs.lootpanel.mine

/** The mine, a game to click and wait. Every answer contains the work of the helpers until now. */
interface MineService {
    /** @param hits those since the last call, 0 to only look */
    fun dig(userId: String, hits: Int): MineResponse

    fun hire(userId: String, helper: MineHelper, count: Int): MineResponse

    fun buyTool(userId: String): MineResponse

    /** The next level or rank, only for a kind that works in the mine. */
    fun buyTalent(userId: String, helper: MineHelper): MineResponse

    fun buyPerk(userId: String, perk: MinePerk): MineResponse

    /** Takes the relics out of one chest or of all of them. */
    fun openChests(userId: String, all: Boolean): MineResponse

    /** Takes the reward for the next step, once. */
    fun claimGoal(userId: String, goal: MineGoal): MineResponse

    fun catchDrop(userId: String): MineResponse

    /** All helpers join in for the next hits. */
    fun startSteam(userId: String): MineResponse

    /** From the shop. Fails without helpers, because it is worth as much as their work. */
    fun buyVein(userId: String, price: Long): MineResponse

    /** How many more coins the pinned bot of the user earns in an hour. */
    fun partnerCoins(userId: String): Long

    /** Pays coins to dig in the shaft of all users. */
    fun digShared(userId: String, coins: Long): MineResponse

    /** Leaves everything behind for stars. */
    fun moveOn(userId: String): MineResponse
}
