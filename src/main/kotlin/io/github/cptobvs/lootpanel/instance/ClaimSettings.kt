package io.github.cptobvs.lootpanel.instance

import com.fasterxml.jackson.annotation.JsonFormat
import io.github.cptobvs.lootpanel.settings.HOURS_PER_WEEK
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.persistence.Embeddable
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import java.time.LocalTime

/** What the owner of a bot that claims games can choose. The API uses the same form. */
@Embeddable
data class ClaimSettings(
    /** Null for the interval in the rules, which is also the shortest one. */
    @field:Min(1) @field:Max(HOURS_PER_WEEK) val intervalHours: Int? = null,
    /** Look for games once a day at this time instead of in an interval. */
    @field:JsonFormat(pattern = "HH:mm")
    @field:Schema(type = "string", example = "18:30")
    val dailyAt: LocalTime? = null,
    /** Also look at each start. The bot always does on its first one and after a login. */
    val searchOnStart: Boolean = false,
    /** The bot skips a DLC without its game, but adds the game first if that is free. */
    val steamDlcs: Boolean = false,
    /** Also look in Steam's own search, not only at the giveaways that GamerPower lists. */
    val steamSearch: Boolean = true,
    /** Epic Games only hands out a DLC to owners of its game. */
    val epicDlcs: Boolean = false,
    val epicAndroid: Boolean = true,
    val epicIos: Boolean = true,
    /** Games of other publishers that cost nothing for a while. Only LootPanel itself claims them. */
    val epicDiscounts: Boolean = false,
    val microsoftDlcs: Boolean = false,
    /** How long the bot waits for a login before it goes on to the next store. */
    @field:Min(3) @field:Max(120) val loginMinutes: Int = 30,
)
