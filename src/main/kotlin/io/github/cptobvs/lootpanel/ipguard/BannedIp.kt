package io.github.cptobvs.lootpanel.ipguard

import io.github.cptobvs.lootpanel.common.BaseEntity
import jakarta.persistence.Entity
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant

@Entity
@Table(name = "banned_ips")
class BannedIp(
    var ipAddress: String,
    var bannedAt: Instant,
    var bannedUntil: Instant,
    /** Unknown paths that led to the ban, 0 if an admin set it. */
    var hitCount: Int,
) : BaseEntity()

interface BannedIpRepository : JpaRepository<BannedIp, String> {
    fun findByBannedUntilAfterOrderByBannedAtDesc(now: Instant): List<BannedIp>

    fun deleteByIpAddress(ipAddress: String): Long

    fun deleteByBannedUntilBefore(now: Instant)
}
