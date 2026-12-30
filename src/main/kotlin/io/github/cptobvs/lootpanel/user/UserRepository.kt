package io.github.cptobvs.lootpanel.user

import io.github.cptobvs.lootpanel.common.ConflictException
import jakarta.persistence.LockModeType
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

interface UserRepository : JpaRepository<User, String> {
    /** Waits for other transactions that change this user or depend on it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    fun findLockedById(id: String): User?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findLockedByRoleOrderById(role: UserRole): List<User>

    fun findByUsername(username: String): User?

    fun findByUsernameKey(key: String): User?

    fun existsByUsernameIgnoreCase(username: String): Boolean

    fun findByRoleInAndBlockedFalse(roles: Collection<UserRole>): List<User>

    fun findAllByOrderByCreatedAt(): List<User>

    @Query("select u.id from User u where not u.onLeaderboard")
    fun findHiddenIds(): Set<String>

    @Modifying
    @Transactional
    @Query("update User u set u.lastSeenAt = :time where u.id = :id")
    fun updateLastSeen(id: String, time: Instant): Int
}

/** Fails if the name is taken. The database notices when someone else takes it at the same moment. */
fun UserRepository.add(user: User): User {
    if (existsByUsernameIgnoreCase(user.username)) throw ConflictException(NAME_TAKEN)
    return store(user)
}

/** Fails like [add]. Changing only upper and lower case is fine. */
fun UserRepository.rename(user: User, name: String): User {
    if (!user.username.equals(name, ignoreCase = true) && existsByUsernameIgnoreCase(name)) {
        throw ConflictException(NAME_TAKEN)
    }
    return store(user.apply { rename(name) })
}

private fun UserRepository.store(user: User): User {
    return try {
        saveAndFlush(user)
    } catch (_: DataIntegrityViolationException) {
        throw ConflictException(NAME_TAKEN)
    }
}

private const val NAME_TAKEN = "Username is already taken"
