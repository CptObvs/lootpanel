package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** The bots whose container uses an older image than the downloaded one. Only a restart updates them. */
@Component
class OutdatedBots(
    private val instances: InstanceRepository,
    private val bots: Bots,
    private val docker: DockerClient,
    private val updates: InstanceUpdates,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Volatile private var ids = emptySet<String>()

    operator fun contains(instanceId: String) = instanceId in ids

    /** Has to be called after each download of an image. */
    @EventListener(ApplicationReadyEvent::class)
    @Synchronized
    fun refresh() {
        val active = instances.findByStatusNot(InstanceStatus.STOPPED)
        val outdated = try {
            findOutdated(active)
        } catch (e: DockerException) {
            logger.warn("Could not compare the images of the bots: {}", e.message)
            return
        }
        val changed = active.filter { (it.id in ids) != (it.id in outdated) }
        ids = outdated
        changed.forEach { updates.publish(it) }
    }

    private fun findOutdated(active: List<Instance>): Set<String> {
        val states = docker.inspect(active.map { it.containerName })
        val downloaded = active.map { it.type }.distinct().associateWith { type ->
            bots.find(type)?.let { docker.findImage(it.image)?.id }
        }
        return active.filter {
            val used = states[it.containerName]?.imageId
            val latest = downloaded[it.type]
            used != null && latest != null && used != latest
        }.mapTo(mutableSetOf()) { it.id }
    }
}
