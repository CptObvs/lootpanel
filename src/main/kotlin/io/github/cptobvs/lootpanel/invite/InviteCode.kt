package io.github.cptobvs.lootpanel.invite

import io.github.cptobvs.lootpanel.common.BaseEntity
import io.github.cptobvs.lootpanel.user.User
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "registration_codes")
class InviteCode(
    var code: String,
    var createdAt: Instant,
    var expiresAt: Instant,
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "created_by") var createdBy: User?,
) : BaseEntity() {
    var usedAt: Instant? = null

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "used_by")
    var usedBy: User? = null

    fun isValidAt(now: Instant) = usedAt == null && expiresAt > now

    fun markAsUsed(user: User, now: Instant) {
        usedAt = now
        usedBy = user
    }
}
