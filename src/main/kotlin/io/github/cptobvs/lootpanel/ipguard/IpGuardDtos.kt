package io.github.cptobvs.lootpanel.ipguard

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import java.time.Instant

private const val MAX_HOURS = 24L * 365 * 10

data class BanRequest(
    val ipAddress: String,
    @field:Min(1)
    @field:Max(MAX_HOURS)
    val durationHours: Int,
)

data class BannedIpResponse(val ipAddress: String, val bannedAt: Instant, val bannedUntil: Instant, val hitCount: Int) {
    constructor(ban: BannedIp) : this(ban.ipAddress, ban.bannedAt, ban.bannedUntil, ban.hitCount)
}

data class ConnectedIpResponse(
    val ipAddress: String,
    val country: String?,
    val countryCode: String?,
    val firstSeen: Instant,
    val lastSeen: Instant,
    val requestCount: Int,
    /** Who was logged in there last. */
    val username: String? = null,
)
