package io.github.cptobvs.lootpanel.user

import io.swagger.v3.oas.annotations.Hidden

/** The logged-in user of a request. */
@Hidden
data class CurrentUser(val id: String, val role: UserRole) {
    fun can(permission: Permission) = permission in role.permissions

    fun canAccessBotsOf(ownerId: String) = id == ownerId || can(Permission.ACCESS_ALL_BOTS)
}

fun User.toCurrentUser() = CurrentUser(id, role)
