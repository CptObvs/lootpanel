package io.github.cptobvs.lootpanel.instance

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/** Tells the web app about news of running bots that are not part of the database. */
@Component
class InstanceUpdates(
    private val instances: InstanceRepository,
    private val events: ApplicationEventPublisher,
    private val transaction: TransactionTemplate,
) {
    /**
     * Publish the bot as it is now, because it may have changed since it was [observed].
     * Returns false if that run of the bot is over, so that the news are outdated.
     */
    fun publish(observed: Instance): Boolean = transaction.execute {
        val current = instances.findLockedById(observed.id) ?: return@execute false
        events.publishEvent(InstanceChanged(current))
        current.status == InstanceStatus.RUNNING && current.lastStartedAt == observed.lastStartedAt
    }
}
