package io.github.cptobvs.lootpanel.security

import io.github.cptobvs.lootpanel.user.UserResponse

interface AuthService {
    fun login(username: String, password: String, ipAddress: String): TokenResponse

    fun register(request: RegisterRequest, ipAddress: String): TokenResponse

    /** Change the password and log out everywhere. The returned token replaces the current one. */
    fun changePassword(userId: String, request: ChangePasswordRequest): TokenResponse

    /** The user stays logged in, but needs the new name for the next login. */
    fun changeUsername(userId: String, username: String): UserResponse

    fun profile(userId: String): UserResponse
}
