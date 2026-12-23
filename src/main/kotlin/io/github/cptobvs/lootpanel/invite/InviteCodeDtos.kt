package io.github.cptobvs.lootpanel.invite

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import java.time.Instant

private const val MAX_HOURS = 24L * 365

data class GenerateCodeRequest(
    @field:Min(1) @field:Max(MAX_HOURS) val expiresInHours: Int,
)

data class InviteCodeResponse(
    val id: String,
    val code: String,
    val createdAt: Instant,
    val expiresAt: Instant,
    val usedAt: Instant?,
    val usedBy: String?,
    val createdByUsername: String?,
    val isValid: Boolean,
)

fun InviteCode.toResponse(now: Instant) = InviteCodeResponse(
    id = id,
    code = code,
    createdAt = createdAt,
    expiresAt = expiresAt,
    usedAt = usedAt,
    usedBy = usedBy?.username,
    createdByUsername = createdBy?.username,
    isValid = isValidAt(now),
)
