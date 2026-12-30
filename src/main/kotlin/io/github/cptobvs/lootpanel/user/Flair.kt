package io.github.cptobvs.lootpanel.user

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue

/** A small picture next to a name, bought with coins. */
enum class Flair(
    @get:JsonValue override val value: String,
    val price: Long,
) : NamedValue {
    HEART("heart", 250),
    TICKET("ticket", 250),
    GHOST("ghost", 500),
    HANDHELD("handheld", 750),
    CHEST("chest", 1_000),
    CROWN("crown", 2_500),
}
