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

    fun findByStatus(status: InstanceStatus): List<Instance>

    fun findByStatusAndWaitsForDropsTrue(status: InstanceStatus): List<Instance>

    /** Bots that failed and shall start again by now. */
    fun findByStatusAndRetryAtBefore(status: InstanceStatus, time: Instant): List<Instance>

    fun findByRetryAtNotNull(): List<Instance>

    fun findByStatusNot(status: InstanceStatus): List<Instance>

    fun existsByStatusNot(status: InstanceStatus): Boolean

    fun countByStatus(status: InstanceStatus): Long

    fun countByUserId(userId: String): Long
}
