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
    /** On Steam, Epic Games and Microsoft. */
    val claimDlcs: Boolean = false,
    /** Those of Epic Games for Android and iOS. */
    val claimMobileGames: Boolean = true,
    /** How long the bot waits for a login before it goes on to the next store. */
    @field:Min(3) @field:Max(120) val loginMinutes: Int = 30,
    /** Tell the user on Discord when a login is needed. */
    val loginMessages: Boolean = true,
)
