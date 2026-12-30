package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.results.FreeGame
import java.time.Instant

/**
 * @property offers null if the store does not answer
 * @property account null if none is connected
 */
data class StoreResponse(val store: GameStore, val offers: StoreOffers?, val account: StoreAccountResponse?)

/**
 * @property signedIn false if the user has to log in again
 * @property games what LootPanel has claimed or tried to, the newest first
 */
data class StoreAccountResponse(
    val name: String,
    val signedIn: Boolean,
    val lastCheckedAt: Instant?,
    val options: StoreOptions,
    val games: List<FreeGame>,
)

/**
 * What to claim besides the usual free games. Only Epic has them.
 *
 * @property mobile the free games for Android and iOS
 * @property discounts games of other publishers that cost nothing for a while
 */
data class StoreOptions(val mobile: Boolean, val discounts: Boolean)

/** @property redirect how the address of the page after the login starts. Null if confirming at the store is enough. */
data class StoreLoginResponse(val url: String, val redirect: String?)

/** @property connected false as long as the user has not confirmed */
data class StoreLoginState(val connected: Boolean)

/** @property address the one of the page after the login */
data class StoreLoginRequest(val address: String)

/** Lets LootPanel claim free games itself. Users only ever see their own accounts. */
interface StoreService {
    fun all(userId: String): List<StoreResponse>

    fun startLogin(userId: String, store: String): StoreLoginResponse

    fun finishLogin(userId: String, store: String, address: String)

    /** Connects the account if the user has confirmed the login at the store. */
    fun checkLogin(userId: String, store: String): StoreLoginState

    fun setOptions(userId: String, store: String, options: StoreOptions)

    /** Looks for new games in the background, also for those that the store has refused before. */
    fun check(userId: String, store: String)

    fun disconnect(userId: String, store: String)
}
