package io.github.cptobvs.lootpanel.user

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue

/** What a user may do. The code only asks for permissions, never for roles. */
enum class Permission(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** See and control the bots of everyone. Their web UIs stay closed. */
    ACCESS_ALL_BOTS("access_all_bots"),

    /** Any number of bots and invitation codes. */
    UNLIMITED("unlimited"),

    /** Includes giving roles and resetting passwords, so whoever has it can get every other permission. */
    MANAGE_USERS("manage_users"),

    /** Rules, backups, updates, log and blocked addresses. */
    MANAGE_SERVER("manage_server"),
}

/** A new role only needs a line here and its name in the web app. */
enum class UserRole(
    @get:JsonValue override val value: String,
    val permissions: Set<Permission>,
) : NamedValue {
    ADMIN("admin", Permission.entries.toSet()),
    USER("user", emptySet()),
    ;

    companion object {
        fun having(permission: Permission) = entries.filter { permission in it.permissions }
    }
}
