package io.github.cptobvs.lootpanel.user

import io.github.cptobvs.lootpanel.common.BoundedMap
import io.github.cptobvs.lootpanel.common.normalizeIp
import io.github.cptobvs.lootpanel.ipguard.VisitorService
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Notes who uses the panel and from where, for the admins. */
@Component
class UserActivity(private val users: UserRepository, private val visitors: VisitorService, private val clock: Clock) {
    private val saved = BoundedMap<String, Instant>(MAX_USERS)

    /** Called for every request, so only a few of them reach the database. */
    fun record(userId: String, ipAddress: String) {
        normalizeIp(ipAddress)?.let { visitors.recordUser(it, userId) }
        val now = clock.instant()
        val isDue = synchronized(saved) {
            (saved[userId]?.let { it <= now - INTERVAL } ?: true).also { if (it) saved[userId] = now }
        }
        if (isDue) users.updateLastSeen(userId, now)
    }

    private companion object {
        const val MAX_USERS = 1000
        val INTERVAL: Duration = Duration.ofMinutes(5)
    }
}
