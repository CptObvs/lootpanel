package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.notification.DropsClaimed
import io.github.cptobvs.lootpanel.notification.UserNotification
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Stores what the bots tell about claimed drops, and reports new ones. */
@Component
class DropRecorder(
    private val drops: ClaimedDropRepository,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) {
    fun record(instance: Instance, claimed: List<ClaimedDrop>) {
        val now = clock.instant()
        val oldest = now - NEWS_AGE
        // The database does not know every time that a bot may claim.
        val news = claimed.filter { it.claimedAt > Instant.EPOCH && it.claimedAt < now + NEWS_AGE }
            .filter { drops.add(instance.id, it) && it.claimedAt > oldest && !drops.isRepeat(instance.id, it) }
        if (news.isNotEmpty()) {
            val notification = DropsClaimed(news.map(ClaimedDrop::reward))
            events.publishEvent(UserNotification(instance.userId, notification, instance.id))
        }
    }

    private companion object {
        /** Keeps the first check from reporting old drops. */
        val NEWS_AGE: Duration = Duration.ofDays(1)
    }
}
