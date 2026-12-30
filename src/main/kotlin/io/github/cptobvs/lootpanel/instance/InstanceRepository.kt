package io.github.cptobvs.lootpanel.instance

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.time.Instant

interface InstanceRepository : JpaRepository<Instance, String> {
    /** Waits for other transactions that change this instance. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Instance i where i.id = :id")
    fun findLockedById(id: String): Instance?

    fun findAllByOrderByCreatedAt(): List<Instance>

    fun findByUserIdOrderByCreatedAt(userId: String): List<Instance>

    @Query("select i.id from Instance i where i.userId = :userId and i.pinned")
    fun findPinnedIds(userId: String): List<String>

    fun findByType(type: String): List<Instance>

    fun findByStatus(status: InstanceStatus): List<Instance>

    fun findByStatusAndWaitsForDropsTrue(status: InstanceStatus): List<Instance>

    /** Bots that failed and shall start again by now. */
    fun findByStatusAndRetryAtBefore(status: InstanceStatus, time: Instant): List<Instance>

    /** Those that run, and those that would start again by themselves. */
    @Query(
        """
        select i from Instance i
        where i.status = RUNNING or i.retryAt is not null or (i.status = STOPPED and i.waitsForDrops)
        """,
    )
    fun findActive(): List<Instance>

    /** Without those of blocked users, and those that wait for drops and start in time by themselves. */
    @Query(
        """
        select i from Instance i
        where i.status = STOPPED and not i.waitsForDrops
            and i.userId not in (select u.id from User u where u.blocked)
        """,
    )
    fun findStartable(): List<Instance>

    fun findByStatusNot(status: InstanceStatus): List<Instance>

    fun existsByStatusNot(status: InstanceStatus): Boolean

    fun countByStatus(status: InstanceStatus): Long

    fun countByUserId(userId: String): Long

    fun countBySteamLoginNotNull(): Long

    fun existsBySteamLogin(steamLogin: String): Boolean
}
