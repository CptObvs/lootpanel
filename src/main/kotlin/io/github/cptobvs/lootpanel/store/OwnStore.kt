package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.instance.ClaimSettings
import java.time.Duration
import java.time.Instant

/**
 * The store does not accept the login any more, so the user has to log in again.
 *
 * @property hint what the user has to do before that
 */
class StoreLoginEnded(code: String, val hint: String? = null) : Exception(code)

/**
 * @property namespace only Epic has them
 * @property isExtra one that the user has asked for in addition to the usual free games
 */
data class StoreOffer(
    val title: String,
    val id: String,
    val endsAt: Instant,
    val namespace: String = "",
    val isExtra: Boolean = false,
)

/** A login that waits for the user. */
sealed interface PendingLogin {
    /** The login page of the store. */
    val url: String
}

/**
 * The user brings back the address of the page after the login.
 *
 * @property state part of that address, if the store supports it
 * @property finish exchanges the code from that address
 */
class AddressLogin(override val url: String, val state: String?, val finish: (code: String) -> StoreLogin) :
    PendingLogin

/**
 * The user only confirms the login at the store.
 *
 * @param currentUrl may change while the store waits
 * @property pause how long to wait before asking again
 * @property ask null until then. Fails with [StoreLoginEnded] if it is too late.
 */
class ConfirmedLogin(private val currentUrl: () -> String, val pause: Duration, val ask: () -> StoreLogin?) :
    PendingLogin {
    override val url get() = currentUrl()
}

/** @property session what the store wants to keep about the login. Never store it unencrypted. */
data class StoreLogin(val accountId: String, val name: String, val country: String, val session: StoreSession)

/** @property renewAt when to exchange the tokens for new ones */
class StoreSession(val text: String, val renewAt: Instant)

sealed interface ClaimAnswer {
    data object Accepted : ClaimAnswer

    data object AlreadyOwned : ClaimAnswer

    /** @property detail one of [ClaimDetail] */
    data class Refused(val detail: String) : ClaimAnswer
}

/** Why a game is still open. The web app translates them, as those of the Games Claimer. */
object ClaimDetail {
    const val NO_ANSWER = "no answer"
    const val UNCONFIRMED = "unconfirmed"
    const val NOT_FREE = "not free"
    const val BLOCKED = "blocked"
    const val CAPTCHA = "challenge"
    const val CHECKOUT = "checkout"
    const val BASE_GAME = "base game"
    const val TERMS = "terms"
}

/** One account at one store, for as long as its games are claimed. */
interface StoreVisit {
    /** Whether the game was there at the beginning of the visit. */
    fun had(offer: StoreOffer): Boolean

    /** Asked right before claiming, so that LootPanel never buys anything. */
    fun isFree(offer: StoreOffer): Boolean

    fun claim(offer: StoreOffer): ClaimAnswer

    /** Whether the game is there by now. */
    fun has(offer: StoreOffer): Boolean
}

/**
 * A store where LootPanel claims like the store's own program. The user logs in on the store's own page, so LootPanel
 * never sees a password. Where a store wants a captcha, it stays with the user.
 */
interface OwnStore {
    val store: GameStore

    /** Where the store sends the browser after the login. */
    val redirect: String

    /** Fails with a RestClientException if there is no answer. */
    fun startLogin(): PendingLogin

    /** The old tokens may stop working at once. Fails with [StoreLoginEnded] if the user has to log in again. */
    fun renew(session: String): StoreSession

    fun logOut(session: String)

    /**
     * Where users claim the current games in their own browser, by title. Fails with a RestClientException if there is
     * no answer.
     */
    fun claimUrls(): Map<String, String>

    /** What this account shall claim now. Fails with a RestClientException if there is no answer. */
    fun offersFor(account: StoreAccount, wanted: ClaimSettings): List<StoreOffer>

    fun visit(account: StoreAccount, session: String): StoreVisit
}
