package io.github.cptobvs.lootpanel.settings

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min

const val HOURS_PER_WEEK = 168L

/** Below this, the browsers of the bots do not start. */
private const val MIN_MEMORY_MEGABYTES = 512L

/** All settings. Reading and writing use the same form. */
data class SettingsDto(
    @field:Min(0) @field:Max(100) val maxBotsPerUser: Int,
    /** Null for no limit. */
    @field:Min(MIN_MEMORY_MEGABYTES) @field:Max(65_536) val botMemoryMegabytes: Int?,
    @field:Min(1) @field:Max(HOURS_PER_WEEK) val gamesIntervalHours: Int,
    val restartOutdatedBots: Boolean,
    @field:Min(1) @field:Max(365) val backupsToKeep: Int,
    val countryLookup: Boolean,
)
