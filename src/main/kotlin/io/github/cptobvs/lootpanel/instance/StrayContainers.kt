package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.bot.BotFiles
import io.github.cptobvs.lootpanel.docker.ContainerPhase
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.task.AsyncTaskExecutor
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import kotlin.io.path.exists

/**
 * Stops containers that should not run according to the database, e.g. after an older backup was restored.
 * The [InstanceMonitor] only looks at bots that should.
 */
@Component
class StrayContainers(
    private val instances: InstanceRepository,
    private val docker: DockerClient,
    private val files: BotFiles,
    private val applicationTaskExecutor: AsyncTaskExecutor,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @EventListener(ApplicationReadyEvent::class)
    fun stopInBackground() = applicationTaskExecutor.execute(::stop)

    fun stop() = try {
        val names = docker.containerNames().filter { Instance.idOf(it) != null }
        docker.inspect(names).values.filter { it.phase != ContainerPhase.STOPPED }
            .mapNotNull { Instance.idOf(it.name) }
            // Another LootPanel on this server may have bots, too.
            .filter { files.directory(it).exists() && shouldNotRun(it) }
            .forEach {
                docker.stop(Instance.containerName(it))
                logger.info("Stopped the bot {}, which should not run", it)
            }
    } catch (e: DockerException) {
        logger.warn("Could not look for stray containers: {}", e.message)
    }

    private fun shouldNotRun(id: String) =
        instances.findByIdOrNull(id).let { it == null || it.status == InstanceStatus.STOPPED }
}
