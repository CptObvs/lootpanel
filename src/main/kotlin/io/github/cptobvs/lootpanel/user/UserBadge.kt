package io.github.cptobvs.lootpanel.user

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue

/** A word next to a name for one day. A fixed choice, so that nobody has to watch what users write there. */
enum class UserBadge(
    @get:JsonValue override val value: String,
) : NamedValue {
    LUCKY("lucky"),
    UNLUCKY("unlucky"),
    NIGHT_OWL("night_owl"),
    BOSS("boss"),
    VIP("vip"),
    BIRTHDAY("birthday"),
}
