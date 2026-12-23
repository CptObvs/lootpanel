package io.github.cptobvs.lootpanel.bot

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue

/** The values are the names that Free-Games-Claimer-Remaster uses. */
enum class GameStore(
    @get:JsonValue override val value: String,
) : NamedValue {
    EPIC("epic"),
    PRIME("prime"),
    GOG("gog"),
    STEAM("steam"),
    MICROSOFT("microsoft"),
    UBISOFT("ubisoft"),
    ITCH("itchio"),
    INDIEGALA("indiegala"),
    FANATICAL("fanatical"),
    ;

    companion object {
        /** The others need an account that few people have. */
        val DEFAULT = listOf(EPIC, PRIME, GOG, STEAM)
    }
}
