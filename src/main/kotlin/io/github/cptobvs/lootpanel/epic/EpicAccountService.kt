package io.github.cptobvs.lootpanel.epic

import io.github.cptobvs.lootpanel.results.FreeGame
import java.time.Instant

/**
 * @property name null if no account is connected
 * @property signedIn false if the user has to log in again
 * @property games what LootPanel has claimed or tried to, the newest first
 */
data class EpicAccountResponse(
    val name: String?,
    val signedIn: Boolean,
    val lastCheckedAt: Instant?,
    val games: List<FreeGame>,
)

data class EpicLoginResponse(val url: String)

/** @property address the one of the page that did not load after the login */
data class EpicLoginRequest(val address: String)

/** Lets LootPanel claim the free games of Epic itself. Users only ever see their own account. */
interface EpicAccountService {
    fun account(userId: String): EpicAccountResponse

    fun startLogin(userId: String): EpicLoginResponse

    fun finishLogin(userId: String, address: String): EpicAccountResponse

    /** Looks for new games in the background, also for those that Epic has refused before. */
    fun check(userId: String)

    fun disconnect(userId: String)
}
