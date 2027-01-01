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
     * @param canSleep whether a running bot neither has something to do nor needs its owner
     * @param mustWake whether there is something to do for a bot that sleeps
     */
    fun apply(type: String, canSleep: (Instance) -> Boolean, mustWake: (Instance) -> Boolean) {
        val now = clock.instant()
        instances.findByStatusAndWaitsForDropsTrue(InstanceStatus.STOPPED).filter { it.type == type }.forEach {
            when {
                it.expiresAt?.isBefore(now) == true -> lifecycle.expire(it)
                !it.savesPower || mustWake(it) -> lifecycle.resume(it.id)
            }
        }
        instances.findByStatus(InstanceStatus.RUNNING)
            .filter { it.type == type && it.savesPower }
            .filter { it.lastStartedAt?.isBefore(now - SETTLING_TIME) == true && it.loginStore == null }
            .filter(canSleep)
            .forEach(lifecycle::pause)
    }

    private companion object {
        /** So that the bot can log in and find out what it already has. */
        val SETTLING_TIME: Duration = Duration.ofMinutes(15)
    }
}
