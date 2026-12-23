package io.github.cptobvs.lootpanel.user

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query

interface UserRepository : JpaRepository<User, String> {
    /** Waits for other transactions that change this user or depend on it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    fun findLockedById(id: String): User?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findLockedByRoleOrderById(role: UserRole): List<User>

    fun findByUsername(username: String): User?

    fun existsByUsernameIgnoreCase(username: String): Boolean

    fun findByRoleIn(roles: Collection<UserRole>): List<User>

    fun findByBlockedTrue(): List<User>

    fun findAllByOrderByCreatedAt(): List<User>
}
