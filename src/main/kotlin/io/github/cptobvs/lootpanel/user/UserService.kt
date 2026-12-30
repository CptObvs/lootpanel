package io.github.cptobvs.lootpanel.user

interface UserService {
    fun giveCoins(userId: String, amount: Long)

    fun list(): List<UserResponse>

    /** Create a user with a random password and return it. */
    fun create(username: String): String

    fun updateRole(userId: String, role: UserRole): UserResponse

    fun updateLimits(userId: String, limits: UpdateLimitsRequest): UserResponse

    /** Blocked users cannot log in, are logged out everywhere and their bots stop. */
    fun updateBlocked(userId: String, blocked: Boolean, requestedBy: String): UserResponse

    /** Set a random password and return it. */
    fun resetPassword(userId: String): String

    /** Delete the user with all their bots. */
    fun delete(userId: String, requestedBy: String)
}
