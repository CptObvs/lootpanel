package io.github.cptobvs.lootpanel.user

import io.github.cptobvs.lootpanel.common.BaseEntity
import io.github.cptobvs.lootpanel.notification.NotificationKind
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "users")
class User(
    var username: String,
    var passwordHash: String,
    @Enumerated(EnumType.STRING) var role: UserRole = UserRole.USER,
    var createdAt: Instant,
) : BaseEntity() {
    /** Unique, so that nobody can register the name of someone else in another spelling. */
    var usernameKey: String? = username.lowercase()

    /** Null for the limit from the settings. */
    var maxBots: Int? = null
    var blocked: Boolean = false
    var maxInviteCodes: Int = DEFAULT_INVITE_CODES
    var tokenVersion: Int = 0
    var discordWebhook: String? = null

    @Enumerated(EnumType.STRING)
    var mutedNotifications: List<NotificationKind> = emptyList()

    /** Whether others see them there. */
    var onLeaderboard: Boolean = true

    /** Null without one. The coins are not here, because they change outside of this class. */
    @Enumerated(EnumType.STRING)
    var flair: Flair? = null

    @Enumerated(EnumType.STRING)
    var nameColor: NameColor? = null

    /** For one day, see [badgeAt]. */
    @Enumerated(EnumType.STRING)
    var badge: UserBadge? = null
    var badgeUntil: Instant? = null

    /** Null for users who have not come back since it is recorded. */
    var lastSeenAt: Instant? = null

    fun can(permission: Permission) = permission in role.permissions

    fun wants(kind: NotificationKind) = kind !in mutedNotifications

    fun badgeAt(now: Instant) = badge?.takeIf { badgeUntil?.isAfter(now) == true }

    fun rename(name: String) {
        username = name
        usernameKey = name.lowercase()
    }

    /** Set a new password and log the user out everywhere. */
    fun changePassword(hash: String) {
        passwordHash = hash
        tokenVersion++
    }

    private companion object {
        const val DEFAULT_INVITE_CODES = 2
    }
}
