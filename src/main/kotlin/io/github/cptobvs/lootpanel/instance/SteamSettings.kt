package io.github.cptobvs.lootpanel.instance

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import jakarta.persistence.Embeddable
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.validation.constraints.Pattern

/** Which games a Steam bot plays first. */
enum class FarmingOrder(
    @get:JsonValue override val value: String,
) : NamedValue {
    MOST_CARDS("most_cards"),
    FEWEST_CARDS("fewest_cards"),
    MOST_PLAYED("most_played"),
    LEAST_PLAYED("least_played"),
}

/** What the owner of a Steam bot can choose. The API uses the same form. */
@Embeddable
data class SteamSettings(
    @Enumerated(EnumType.STRING) val farmingOrder: FarmingOrder = FarmingOrder.MOST_CARDS,
    /** Steam does not refund games that were played for two hours. */
    val skipRefundable: Boolean = true,
    val skipUnplayed: Boolean = false,
    /** Friends see the account online and in the game. */
    val showOnline: Boolean = false,
    /** For old accounts without refunds. Others only get cards after some hours in a game. */
    val cardsAtOnce: Boolean = false,
    /** Add games to the library that are free for a short time. The panel does this, so it needs no restart. */
    val claimGames: Boolean = false,
    /** The same for DLCs. */
    val claimExtras: Boolean = false,
    /** What friends see instead of the game. ArchiSteamFarm would replace text in braces. */
    @field:Pattern(regexp = "[^{}\\p{Cntrl}]{1,60}", message = "must have at most 60 characters and no braces")
    val statusText: String? = null,
)
