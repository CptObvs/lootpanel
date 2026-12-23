package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.BotFolder
import io.github.cptobvs.lootpanel.docker.ContainerSpec
import io.github.cptobvs.lootpanel.docker.PublishedPort
import io.github.cptobvs.lootpanel.instance.Instance
import org.springframework.util.unit.DataSize

/** A bot with a web UI and a data folder. */
abstract class BrowserBot(protected val settings: AppProperties.Bots) : Bot {
    final override val updatesOnStart = true
    abstract override val webUi: WebUi

    protected abstract val dataPath: String
    protected open val temporaryFolders: List<String> = emptyList()

    protected open fun environment(instance: Instance): Map<String, String> = emptyMap()

    /** Empty for the one from the image, which starts the bot. */
    protected open fun command(instance: Instance): List<String> = emptyList()

    final override fun prepare(instance: Instance) = ContainerSpec(
        name = instance.containerName,
        image = image,
        command = command(instance),
        environment = mapOf("TZ" to settings.timezone.id) + environment(instance),
        folders = listOf(BotFolder(BotFiles.DATA_DIRECTORY, dataPath)),
        temporaryFolders = temporaryFolders,
        publishedPort = PublishedPort(checkNotNull(instance.port), webUi.containerPort),
        sharedMemoryBytes = SHARED_MEMORY.toBytes(),
    )

    companion object {
        /** Browsers crash with Docker's small default. */
        val SHARED_MEMORY = DataSize.ofMegabytes(256)
    }
}
