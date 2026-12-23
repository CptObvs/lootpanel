package io.github.cptobvs.lootpanel.user

import io.github.cptobvs.lootpanel.common.ConflictException
import jakarta.persistence.LockModeType
import org.springframework.dao.DataIntegrityViolationException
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

/** Fails if the name is taken. The database notices when someone else takes it at the same moment. */
fun UserRepository.add(user: User): User {
    if (existsByUsernameIgnoreCase(user.username)) throw ConflictException(NAME_TAKEN)
    return try {
        saveAndFlush(user)
    } catch (_: DataIntegrityViolationException) {
        throw ConflictException(NAME_TAKEN)
    }
}

private const val NAME_TAKEN = "Username is already taken"
