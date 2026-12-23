package io.github.cptobvs.lootpanel.storage

import io.github.cptobvs.lootpanel.bot.BotFiles
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.update.PanelComponent
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

@Service
class StorageServiceImpl(
    private val instances: InstanceRepository,
    private val bots: Bots,
    private val files: BotFiles,
    private val docker: DockerClient,
) : StorageService {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun usage() = withDocker {
        val images = PanelComponent.entries.map { it.displayName to it.image } +
            bots.all.map { it.displayName to it.image }
        StorageResponse(
            images = images.mapNotNull { (name, image) ->
                docker.findImage(image)?.let { ImageSize(name, it.sizeBytes) }
            },
            bots = instances.findAll().map { BotSize(it.id, files.sizeOf(it.id)) }.sortedByDescending { it.sizeBytes },
            leftovers = findLeftovers().map { LeftoverSize(it, files.sizeOf(it)) }.sortedByDescending { it.sizeBytes },
            buildCacheBytes = docker.buildCacheBytes(),
        )
    }

    override fun cleanUp() = withDocker {
        val leftovers = findLeftovers()
        leftovers.forEach {
            docker.remove(Instance.containerName(it))
            docker.deleteFolder(Instance.containerName(it))
        }
        docker.deleteBuildCache()
        logger.info("Cleaned up after {} old bots", leftovers.size)
    }

    /**
     * Ids without a bot. The database comes last, otherwise a bot that is just being created would look like
     * a leftover. Other folders and containers are none of our business, even if their name looks similar.
     */
    private fun findLeftovers(): Set<String> {
        val containers = docker.containerNames()
            .map { it.removePrefix(Instance.CONTAINER_PREFIX) }
        val candidates = (files.instanceIds() + containers).filter(BOT_ID::matches)
        return candidates.toSet() - instances.findAll().map(Instance::getId).toSet()
    }

    private fun <T> withDocker(action: () -> T): T = try {
        action()
    } catch (e: DockerException) {
        throw BadGatewayException("Docker reports an error: ${e.message}")
    }

    private companion object {
        val BOT_ID = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
    }
}
