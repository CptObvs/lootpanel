package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.docker.ContainerPhase
import io.github.cptobvs.lootpanel.docker.ContainerState
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock

/** Compares the database with Docker, because containers also stop, crash or vanish on their own. */
@Component
class InstanceMonitor(
    private val instances: InstanceRepository,
    private val lifecycle: InstanceLifecycle,
    private val docker: DockerClient,
    private val watchers: List<InstanceWatcher>,
    private val crashingBots: CrashingBots,
    private val events: ApplicationEventPublisher,
    private val transaction: TransactionTemplate,
    clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val crashes = CrashDetector(clock)

    @Scheduled(initialDelayString = INTERVAL, fixedDelayString = INTERVAL)
    fun check() {
        val active = instances.findByStatusNot(InstanceStatus.STOPPED)
        crashes.retain(active.mapTo(mutableSetOf(), ::crashKey))
        val states = try {
            docker.inspect(active.map { it.containerName })
        } catch (e: DockerException) {
            // Says nothing about the bots, which keep running while the daemon restarts.
            logger.warn("Could not check the bots: {}", e.message)
            return
        }
        active.forEach { check(it, states[it.containerName]) }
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
            else -> null
        }
        if (crashingBots.update(instance.id, error == null && crashLevel == CrashLevel.REPEATED)) {
            transaction.executeWithoutResult { events.publishEvent(InstanceChanged(instance)) }
        }
        if (error != null) {
            lifecycle.fail(instance, error)
        } else {
            watch(instance)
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
        const val CRASH_LOOP = "The bot crashed too often and was stopped. The console shows why."
    }
}
