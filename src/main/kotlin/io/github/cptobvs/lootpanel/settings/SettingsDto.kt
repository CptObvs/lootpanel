package io.github.cptobvs.lootpanel.settings

import com.fasterxml.jackson.annotation.JsonFormat
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.persistence.Embeddable
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

const val HOURS_PER_WEEK = 168L

/** Below this, the browsers of the bots do not start. */
private const val MIN_MEMORY_MEGABYTES = 512L

/** All settings. Reading and writing use the same form. */
@Embeddable
data class SettingsDto(
    @field:Min(0) @field:Max(100) val maxBotsPerUser: Int,
    /** Null for no limit. */
    @field:Min(MIN_MEMORY_MEGABYTES) @field:Max(65_536) val botMemoryMegabytes: Int?,
    /** After how many days a bot stops by itself. Null for never. Applies from its next start or extension. */
    @field:Min(1) @field:Max(365) val botRuntimeDays: Int?,
    @field:Min(1) @field:Max(HOURS_PER_WEEK) val gamesIntervalHours: Int,
    /** When new bots look for games each day. Null for the interval, which also applies if it is longer than a day. */
    @field:JsonFormat(pattern = "HH:mm")
    @field:Schema(type = "string", example = "18:00")
    val gamesDailyAt: LocalTime?,
    /** Restart bots by themselves when the nightly check has downloaded a newer image. */
    val restartOutdatedBots: Boolean,
    @field:Min(1) @field:Max(365) val backupsToKeep: Int,
    /** Sends visitor addresses to ipwho.is. */
    val countryLookup: Boolean,
) {
    fun expiryFrom(now: Instant): Instant? = botRuntimeDays?.let { now.plus(Duration.ofDays(it.toLong())) }
}
