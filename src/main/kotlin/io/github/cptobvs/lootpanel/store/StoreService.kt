package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.results.FreeGame
import io.github.cptobvs.lootpanel.user.CurrentUser

/** @property redirect how the address of the page after the login starts. Null if confirming at the store is enough. */
data class StoreLoginResponse(val url: String, val redirect: String?)

/**
 * @property connected false as long as the user has not confirmed
 * @property url where to confirm, which may change meanwhile
 */
data class StoreLoginState(val connected: Boolean, val url: String)

/** @property address the one of the page after the login */
data class StoreLoginRequest(val address: String)

/** Connects the games bots to the stores where LootPanel claims itself. Only their owners may do that. */
interface StoreService {
    fun startLogin(botId: String, user: CurrentUser, store: String): StoreLoginResponse

    fun finishLogin(botId: String, user: CurrentUser, store: String, address: String)

    /** Connects the account if the user has confirmed the login at the store. */
    fun checkLogin(botId: String, user: CurrentUser, store: String): StoreLoginState

    fun disconnect(botId: String, user: CurrentUser, store: String)

    /** What LootPanel has claimed for a bot or tried to. What the user has to claim has a link. */
    fun games(botId: String): List<FreeGame>
}
