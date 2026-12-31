package io.github.cptobvs.lootpanel.results

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.NamedValue
import java.time.Instant

enum class GameState(
    @get:JsonValue override val value: String,
) : NamedValue {
    CLAIMED("claimed"),

    /** Was in the library before. */
    OWNED("owned"),

    /** Not claimed, the detail has the reason. */
    OPEN("open"),
}

/** How the bot calls them in [FreeGame.redeemOn]. */
const val LEGACY_GAMES = "legacy games"

data class StoreAccount(val store: GameStore, val name: String)

data class FreeGame(
    val title: String,
    val store: GameStore,
    val state: GameState,
    val detail: String,
    val url: String?,
    /** Null while the bot's files are read, set in the response. */
    val coverUrl: String? = null,
    val time: Instant?,
    val code: String?,
    /** Prime Gaming also hands out codes for other stores. */
    val redeemOn: String?,
    /** Where to redeem the code, if that page is known. */
    val redeemUrl: String? = null,
    /** The user has ticked off the code. Like the cover only set in the response. */
    val redeemed: Boolean = false,
    /** Another store where the user already has the game that the code is for. Also only set in the response. */
    val ownedAt: GameStore? = null,
)

data class RedeemedCodeRequest(val code: String, val redeemed: Boolean)

data class FreeGamesResponse(val accounts: List<StoreAccount>, val games: List<FreeGame>)
