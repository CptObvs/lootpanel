package io.github.cptobvs.lootpanel

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.BotFolders
import io.github.cptobvs.lootpanel.docker.ContainerLog
import io.github.cptobvs.lootpanel.docker.ContainerPhase
import io.github.cptobvs.lootpanel.docker.ContainerSpec
import io.github.cptobvs.lootpanel.docker.ContainerState
import io.github.cptobvs.lootpanel.docker.ContainerStats
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import io.github.cptobvs.lootpanel.docker.DockerRules
import io.github.cptobvs.lootpanel.docker.LocalImage
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** Keeps containers in memory, but uses real folders. */
class FakeDockerClient(properties: AppProperties) : DockerClient {
    private val rules = DockerRules(properties.bots)
    private val folders = BotFolders(properties.instancesDir)
    val states = ConcurrentHashMap<String, ContainerState>()
    val specs = ConcurrentHashMap<String, ContainerSpec>()
    val output = ConcurrentHashMap<String, List<String>>()
    val images = ConcurrentHashMap<String, LocalImage>()

    /** What the registry offers, by image. */
    val published = ConcurrentHashMap<String, String>()
    val pulled = CopyOnWriteArrayList<String>()

    @Volatile var pullError: String? = null

    @Volatile var stopError: String? = null

    /** Called while a container stops. */
    @Volatile var onStop: () -> Unit = {}

    /** Called while a container starts. */
    @Volatile var onRun: () -> Unit = {}

    @Volatile var daemonError: String? = null

    fun reset() {
        listOf(states, specs, output, images, published).forEach { it.clear() }
        pulled.clear()
        pullError = null
        stopError = null
        onRun = {}
        onStop = {}
        daemonError = null
    }

    fun crash(name: String, restarts: Int) {
        states.computeIfPresent(name) { _, state ->
            state.copy(phase = ContainerPhase.RESTARTING, exitCode = 1, restartCount = restarts)
        }
    }

    override fun version() = daemonError?.let { throw DockerException(it) } ?: "29.0"

    override fun containerNames() = states.keys.toSet()

    override fun buildCacheBytes() = 5L

    override fun deleteBuildCache() = Unit

    override fun deleteOldPanelImages() = Unit

    override fun findImage(image: String) = images[image]

    override fun pull(image: String) {
        pulled += image
        pullError?.let { throw DockerException(it) }
        images[image] = LocalImage(published[image] ?: "first", Instant.EPOCH, null)
    }

    override fun run(spec: ContainerSpec) {
        rules.checkSpec(spec)
        folders.prepare(spec, folders.owner())
        onRun()
        specs[spec.name] = spec
        states[spec.name] = ContainerState(spec.name, ContainerPhase.RUNNING, 0, 0, images.getValue(spec.image).id)
    }

    override fun stop(name: String) {
        onStop()
        stopError?.let { throw DockerException(it) }
        states.computeIfPresent(name) { _, state -> state.copy(phase = ContainerPhase.STOPPED) }
    }

    override fun remove(name: String) {
        daemonError?.let { throw DockerException(it) }
        states -= name
    }

    override fun deleteFolder(name: String) {
        folders.delete(name)
    }

    override fun setFolderAside(name: String) = folders.setAside(name)

    override fun deleteOldFolders() = folders.deleteOld()

    override fun setAsideBytes() = folders.setAsideBytes()

    override fun folderSize(name: String) = folders.sizeOf(name)

    override fun readDropHistory(name: String) = folders.readDropHistory(name)

    override fun inspect(names: Collection<String>): Map<String, ContainerState> {
        daemonError?.let { throw DockerException(it) }
        return states.filterKeys { it in names }
    }

    override fun stats(names: Collection<String>) = names.associateWith { ContainerStats(it, 1.5, 1024, 2048) }

    override fun logs(name: String, tail: Int?, follow: Boolean) = object : ContainerLog {
        override val lines = output[name].orEmpty().let { if (tail == null) it else it.takeLast(tail) }.asSequence()

        override fun close() = Unit
    }
}
