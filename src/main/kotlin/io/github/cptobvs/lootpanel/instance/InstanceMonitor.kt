package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.docker.ContainerPhase
import io.github.cptobvs.lootpanel.docker.ContainerState
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Compares the database with Docker, because containers also stop, crash or vanish on their own. */
@Component
class InstanceMonitor(
    private val instances: InstanceRepository,
    private val lifecycle: InstanceLifecycle,
    private val docker: DockerClient,
    private val watchers: List<InstanceWatcher>,
    private val crashingBots: CrashingBots,
    private val updates: InstanceUpdates,
    private val clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val crashes = CrashDetector(clock)

    /** Since when bots do not respond that did before. Others may simply have no working health check. */
    private val hanging = HashMap<String, Instant>()
    private val responded = HashSet<String>()

    @Scheduled(initialDelayString = INTERVAL, fixedDelayString = INTERVAL)
    fun check() {
        val active = instances.findByStatusNot(InstanceStatus.STOPPED)
        val keys = active.mapTo(mutableSetOf(), ::crashKey)
        crashes.retain(keys)
        hanging.keys.retainAll(keys)
        responded.retainAll(keys)
        val states = try {
            docker.inspect(active.map { it.containerName })
        } catch (e: DockerException) {
            // Says nothing about the bots, which keep running while the daemon restarts.
            logger.warn("Could not check the bots: {}", e.message)
            return
        }
        active.forEach { check(it, states[it.containerName]) }
        instances.findByStatusAndRetryAtBefore(InstanceStatus.STOPPED, clock.instant()).forEach(::retry)
    }

    private fun retry(instance: Instance) = try {
        logger.info("Starting {} again, attempt {}", instance.id, instance.retries)
        val _ = lifecycle.resume(instance.id)
    } catch (_: ConflictException) {
        // Its owner was faster.
    }

    private fun isHanging(instance: Instance, state: ContainerState): Boolean {
        val key = crashKey(instance)
        if (state.healthy == true) responded += key
        // Nobody should lose the page while logging in.
        if (state.healthy != false || key !in responded || instance.loginStore != null) {
            hanging -= key
            return false
        }
        val now = clock.instant()
        return hanging.getOrPut(key) { now } < now - PATIENCE
    }

    private fun check(instance: Instance, state: ContainerState?) {
        val exists = state != null && state.phase != ContainerPhase.STOPPED
        if (instance.status != InstanceStatus.RUNNING) {
            lifecycle.reconcile(instance, isRunning = exists)
            return
        }
        val crashLevel = crashes.judge(crashKey(instance), state?.restartCount ?: 0, instance.lastStartedAt)
        val error = when {
            state == null -> "The bot's container was removed"
            !exists -> "The bot stopped with exit code ${state.exitCode}"
            crashLevel == CrashLevel.ENDLESS -> CRASH_LOOP
            isHanging(instance, state) -> "The bot did not respond any more"
            else -> null
        }
        if (crashingBots.update(instance.id, error == null && crashLevel == CrashLevel.REPEATED)) {
            updates.publish(instance)
        }
        when {
            error != null -> lifecycle.fail(instance, error)
            instance.expiresAt?.isBefore(clock.instant()) == true -> lifecycle.expire(instance)
            else -> watch(instance)
        }
    }

    private fun watch(instance: Instance) = watchers.filter { instance.type in it.types }.forEach {
        try {
            it.check(instance)
        } catch (e: Exception) {
            logger.warn("{} failed for {}: {}", it.javaClass.simpleName, instance.id, e.message)
        }
    }

    /** Each start creates a new container with its own counter. */
    private fun crashKey(instance: Instance) = "${instance.id}@${instance.lastStartedAt}"

    private companion object {
        const val INTERVAL = "\${app.bots.monitor-interval}"

        /** Docker already waits for several failed checks. */
        val PATIENCE: Duration = Duration.ofMinutes(10)
        const val CRASH_LOOP = "The bot crashed too often and was stopped. The console shows why."
    }
}
