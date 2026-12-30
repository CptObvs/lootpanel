package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration

/** Stops bots as long as there is nothing to do for them, if their owners want that. */
@Component
class PowerSaver(
    private val instances: InstanceRepository,
    private val lifecycle: InstanceLifecycle,
    private val clock: Clock,
) {
    /**
     * @param isSignedIn whether the bot no longer needs its owner
     * @param hasWork whether there is something to get for the bot
     */
    fun apply(type: String, isSignedIn: (Instance) -> Boolean, hasWork: (Instance) -> Boolean) {
        val now = clock.instant()
        instances.findByStatusAndWaitsForDropsTrue(InstanceStatus.STOPPED).filter { it.type == type }.forEach {
            when {
                it.expiresAt?.isBefore(now) == true -> lifecycle.expire(it)
                !it.savesPower || hasWork(it) -> lifecycle.resume(it.id)
            }
        }
        instances.findByStatus(InstanceStatus.RUNNING)
            .filter { it.type == type && it.savesPower }
            .filter { it.lastStartedAt?.isBefore(now - SETTLING_TIME) == true && isSignedIn(it) && !hasWork(it) }
            .forEach(lifecycle::pause)
    }

    private companion object {
        /** So that the bot can log in and find out what it already has. */
        val SETTLING_TIME: Duration = Duration.ofMinutes(15)
    }
}
