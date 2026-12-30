package io.github.cptobvs.lootpanel.user

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue

/** The colour of a name, bought with coins. */
enum class NameColor(
    @get:JsonValue override val value: String,
    val price: Long,
) : NamedValue {
    MINT("mint", 400),
    SKY("sky", 400),
    CORAL("coral", 400),
    VIOLET("violet", 800),
    GOLD("gold", 2_000),
}
