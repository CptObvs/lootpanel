package io.github.cptobvs.lootpanel.bot

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue

/**
 * The values are the names that Free-Games-Claimer-Remaster uses.
 *
 * @property logName how the bot calls the store in its output
 */
enum class GameStore(
    @get:JsonValue override val value: String,
    val logName: String,
) : NamedValue {
    EPIC("epic", "Epic"),
    PRIME("prime", "Prime"),
    GOG("gog", "GOG"),
    STEAM("steam", "Steam"),
    MICROSOFT("microsoft", "Microsoft"),
    UBISOFT("ubisoft", "Ubisoft"),
    ITCH("itchio", "Itch.io"),
    INDIEGALA("indiegala", "IndieGala"),
    FANATICAL("fanatical", "Fanatical"),
    ;

    companion object {
        /** The others need an account that few people have. */
        val DEFAULT = listOf(EPIC, PRIME, GOG, STEAM)
    }
}
