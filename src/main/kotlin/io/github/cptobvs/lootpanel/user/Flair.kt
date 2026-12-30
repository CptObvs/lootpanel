package io.github.cptobvs.lootpanel.user

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue

/**
 * A small picture next to a name.
 *
 * @property price in coins, null for those that are only found in the mine
 */
enum class Flair(
    @get:JsonValue override val value: String,
    val price: Long?,
) : NamedValue {
    HEART("heart", 250),
    TICKET("ticket", 250),
    MOLE("mole", 400),
    BAT("bat", 400),
    GHOST("ghost", 500),
    HANDHELD("handheld", 750),
    ROBOT("robot", 750),
    CHEST("chest", 1_000),
    GOLEM("golem", 1_500),
    CROWN("crown", 2_500),
    DRAGON("dragon", 5_000),
    PICKAXE("pickaxe", null),
    LASER("laser", null),
    UFO("ufo", null),
}
