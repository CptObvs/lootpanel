package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** The bots that use an older image than the downloaded one, or older files. Only a restart updates them. */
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
        val images = active.associate { it.id to bots.find(it.type)?.imageOf(it) }
        val downloaded = images.values.filterNotNull().distinct().associateWith { docker.findImage(it)?.id }
        return active.filter {
            val used = states[it.containerName]?.imageId
            val latest = downloaded[images[it.id]]
            val hasOldImage = latest != null && used != latest
            used != null && (hasOldImage || bots.find(it.type)?.isOutdated(it) == true)
        }.mapTo(mutableSetOf()) { it.id }
    }
}
