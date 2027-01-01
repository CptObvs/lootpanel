package io.github.cptobvs.lootpanel.bot

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue

/** The bot uses one browser for all small stores. */
private const val SHARED_PROFILE = "base"

/**
 * The values are the names that Free-Games-Claimer-Remaster uses.
 *
 * @property logName how the bot calls the store in its output
 * @property loginUrl where the user logs in
 * @property browserProfile folder of the browser that the bot uses for the store
 * @property needsBrowser false if LootPanel can claim there itself
 */
enum class GameStore(
    @get:JsonValue override val value: String,
    val logName: String,
    val loginUrl: String,
    val browserProfile: String = value,
    val needsBrowser: Boolean = true,
) : NamedValue {
    EPIC("epic", "Epic", "https://www.epicgames.com/id/login", needsBrowser = false),
    PRIME("prime", "Prime", "https://luna.amazon.com/claims/home"),
    GOG(
        "gog",
        "GOG",
        "https://login.gog.com/auth?client_id=46755278331571209" +
            "&redirect_uri=https%3A%2F%2Fwww.gog.com%2Fon_login_success%3FreturnTo%3D%2Fen%2F" +
            "&response_type=code&layout=default",
        needsBrowser = false,
    ),
    STEAM("steam", "Steam", "https://store.steampowered.com/login/", needsBrowser = false),
    MICROSOFT("microsoft", "Microsoft", "https://login.live.com/"),
    UBISOFT("ubisoft", "Ubisoft", "https://account.ubisoft.com/en-US/account-information"),
    ITCH("itchio", "Itch.io", "https://itch.io/login", SHARED_PROFILE),
    INDIEGALA("indiegala", "IndieGala", "https://www.indiegala.com/login", SHARED_PROFILE),
    FANATICAL("fanatical", "Fanatical", "https://www.fanatical.com/en/account", SHARED_PROFILE),
    ;

    companion object {
        /** Few people have an account of the others. */
        val DEFAULT = listOf(EPIC, PRIME, GOG, STEAM)
    }
}
