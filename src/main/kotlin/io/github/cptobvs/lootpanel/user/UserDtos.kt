package io.github.cptobvs.lootpanel.user

import io.github.cptobvs.lootpanel.settings.SettingsDto
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Pattern
import java.time.Instant

const val USERNAME_PATTERN = "[\\w.-]{1,64}"
const val USERNAME_MESSAGE = "only letters, digits and . _ - are allowed (at most 64)"

private const val MAX_GIFT = 1_000_000L

data class UserResponse(
    val id: String,
    val username: String,
    val role: UserRole,
    val permissions: Set<Permission>,
    val blocked: Boolean,
    val createdAt: Instant,
    val maxInviteCodes: Int,
    val notificationsEnabled: Boolean,
    /** Whether others see the user on the leaderboard. */
    val onLeaderboard: Boolean,
    /** Null for users who can have any number. */
    val maxBots: Int?,
    /** Limit for this user only. Null if the limit from the settings applies. */
    val ownMaxBots: Int?,
    /** To within a few minutes. */
    val lastSeenAt: Instant?,
)

data class CreateUserRequest(
    @field:Pattern(regexp = USERNAME_PATTERN, message = USERNAME_MESSAGE) val username: String,
)

data class UpdateRoleRequest(val role: UserRole)

data class UpdateBlockedRequest(val blocked: Boolean)

data class UpdateLimitsRequest(
    @field:Min(0) @field:Max(1000) val maxInviteCodes: Int,
    /** Null for the limit from the settings. */
    @field:Min(0) @field:Max(1000) val maxBots: Int?,
)

data class GiveCoinsRequest(
    @field:Min(1) @field:Max(MAX_GIFT) val amount: Long,
)

data class GeneratedPasswordResponse(val password: String)

fun User.maxBots(settings: SettingsDto): Int? = if (can(Permission.UNLIMITED)) {
    null
} else {
    maxBots
        ?: settings.maxBotsPerUser
}

fun User.toResponse(settings: SettingsDto) = UserResponse(
    id = id,
    username = username,
    role = role,
    permissions = role.permissions,
    blocked = blocked,
    createdAt = createdAt,
    maxInviteCodes = maxInviteCodes,
    notificationsEnabled = discordWebhook != null,
    onLeaderboard = onLeaderboard,
    maxBots = maxBots(settings),
    ownMaxBots = maxBots,
    lastSeenAt = lastSeenAt,
)
