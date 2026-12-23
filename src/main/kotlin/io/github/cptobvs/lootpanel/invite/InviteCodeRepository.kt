package io.github.cptobvs.lootpanel.invite

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import java.time.Instant

interface InviteCodeRepository : JpaRepository<InviteCode, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findLockedByCode(code: String): InviteCode?

    fun countByCreatedByIdAndUsedAtIsNullAndExpiresAtAfter(userId: String, now: Instant): Long

    @EntityGraph(attributePaths = ["createdBy", "usedBy"])
    fun findAllByOrderByCreatedAtDesc(): List<InviteCode>

    @EntityGraph(attributePaths = ["createdBy", "usedBy"])
    fun findByCreatedByIdOrderByCreatedAtDesc(userId: String): List<InviteCode>
}
