package io.github.cptobvs.lootpanel.docker

import io.github.cptobvs.lootpanel.common.CommandException
import io.github.cptobvs.lootpanel.common.CommandResult
import io.github.cptobvs.lootpanel.common.runCommand
import io.github.cptobvs.lootpanel.common.startCommand
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.update.PanelComponent
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import tools.jackson.databind.json.JsonMapper
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** Uses the `docker` command, which is easier to follow and to debug than the HTTP API. */
class CliDockerClient(private val properties: AppProperties, private val json: JsonMapper) : DockerClient {
    private val rules = DockerRules(properties.bots)
    private val folders = BotFolders(properties.instancesDir)
    private val networks = BotNetworks(properties.bots.subnets, ::execute)

    override fun findImage(image: String): LocalImage? {
        rules.checkKnownImage(image)
        val result = execute(listOf("image", "inspect", "--format", "{{json .}}", image))
        if (!result.successful && !result.isNotFound) throw DockerException(result.errors)
        return if (result.successful) DockerOutput.parseImage(json.readTree(result.output)) else null
    }

    override fun version() = docker("version", "--format", "{{.Server.Version}}")

    override fun containerNames(): Set<String> =
        docker("ps", "--all", "--filter", "name=^${Instance.CONTAINER_PREFIX}", "--format", "{{.Names}}")
            .lines()
            .filterTo(mutableSetOf()) { it.startsWith(Instance.CONTAINER_PREFIX) }

    override fun buildCacheBytes(): Long =
        DockerOutput.parseBuildCache(docker("system", "df", "--format", DockerOutput.DISK_USAGE_FORMAT))

    override fun deleteBuildCache() {
        docker("builder", "prune", "--all", "--force", timeout = PRUNE_TIMEOUT)
    }

    /** Without `--all`, Docker only deletes images that have neither a tag nor a container. */
    override fun deleteOldPanelImages() = PanelComponent.entries.forEach {
        val repository = "https://github.com/${it.repository.owner}/${it.repository.name}"
        docker("image", "prune", "--force", "--filter", "label=$SOURCE_LABEL=$repository", timeout = PRUNE_TIMEOUT)
    }

    override fun pull(image: String) {
        rules.checkBotImage(image)
        val previous = findImage(image)?.id
        docker("pull", "--quiet", image, timeout = properties.bots.pullTimeout)
        previous?.let(::removeIfReplaced)
    }

    override fun run(spec: ContainerSpec) {
        rules.checkSpec(spec)
        remove(spec.name)
        networks.create(spec.name)
        val user = rules.userOf(spec, folders.owner())
        folders.prepare(spec, user)
        val arguments = DockerRunArguments.of(spec, folders.of(spec.name), user, properties.bots)
        docker(*arguments.toTypedArray(), timeout = RUN_TIMEOUT)
    }

    override fun stop(name: String) {
        rules.checkContainer(name)
        val timeout = properties.bots.stopTimeout
        val arguments = listOf("stop", "--time", timeout.toSeconds().toString(), name)
        val result = execute(arguments, timeout + COMMAND_TIMEOUT)
        if (!result.successful && !result.isNotFound) throw DockerException(result.errors)
        try {
            folders.deleteCaches(name)
        } catch (e: DockerException) {
            logger.warn("{}: {}", name, e.message) // The bot has stopped nevertheless.
        }
    }

    override fun remove(name: String) {
        val image = inspect(listOf(name))[name]?.imageId
        docker("rm", "--force", name)
        networks.remove(name)
        image?.let(::removeIfReplaced)
    }

    override fun deleteFolder(name: String) {
        rules.checkContainer(name)
        folders.delete(name)
    }

    override fun setFolderAside(name: String) {
        rules.checkContainer(name)
        folders.setAside(name)
    }

    override fun deleteOldFolders() = folders.deleteOld()

    override fun setAsideBytes() = folders.setAsideBytes()

    override fun folderSize(name: String): Long {
        rules.checkContainer(name)
        return folders.sizeOf(name)
    }

    override fun readDropHistory(name: String): String? {
        rules.checkContainer(name)
        return folders.readDropHistory(name)
    }

    /**
     * The image of a bot is an old version if the configuration does not lead to it any more. It still has a tag
     * if the configuration has changed. Docker refuses to delete it while a container uses it.
     */
    private fun removeIfReplaced(imageId: String) {
        if (rules.botImages.none { findImage(it)?.id == imageId }) execute(listOf("rmi", imageId))
    }

    override fun inspect(names: Collection<String>): Map<String, ContainerState> {
        if (names.isEmpty()) return emptyMap()
        names.forEach(rules::checkContainer)
        val result = execute(listOf("inspect", "--type", "container", "--format", DockerOutput.STATE_FORMAT) + names)
        // Missing containers are reported as errors, next to the states of the others.
        if (!result.successful && !result.isNotFound) throw DockerException(result.errors)
        val states = result.output.lines().filter(String::isNotBlank).map(DockerOutput::parseState)
        // Taking a missing answer for a missing container would stop healthy bots.
        if (result.successful && states.size < names.size) throw DockerException("docker inspect gave no full answer")
        return states.associateBy { it.name }
    }

    override fun stats(names: Collection<String>): Map<String, ContainerStats> {
        if (names.isEmpty()) return emptyMap()
        names.forEach(rules::checkContainer)
        val output = docker("stats", "--no-stream", "--format", DockerOutput.STATS_FORMAT, *names.toTypedArray())
        return output.lines().map(DockerOutput::parseStats).associateBy({ it.name }) {
            it.copy(memoryBytes = memoryWithoutFiles(it.name) ?: it.memoryBytes)
        }
    }

    /** Only the API tells the details. Null where there is no such socket, for example on Windows. */
    private fun memoryWithoutFiles(name: String): Long? = try {
        SocketChannel.open(UnixDomainSocketAddress.of(SOCKET)).use { channel ->
            // With HTTP 1.0 the answer simply ends with the connection.
            val request = "GET /containers/$name/stats?stream=false&one-shot=true HTTP/1.0\r\n\r\n"
            channel.write(ByteBuffer.wrap(request.toByteArray()))
            val answer = CompletableFuture.supplyAsync { Channels.newInputStream(channel).readNBytes(MAX_ANSWER_BYTES) }
                .get(API_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
            DockerOutput.parseMemory(json.readTree(answer.decodeToString().substringAfter("\r\n\r\n")))
        }
    } catch (e: Exception) {
        logger.debug("Docker's API does not tell the memory of {}: {}", name, e.message)
        null
    }

    override fun logs(name: String, tail: Int?, follow: Boolean): ContainerLog {
        if (name !in inspect(listOf(name))) return EmptyLog
        val arguments =
            listOf("logs", "--tail", tail?.toString() ?: "all") + (if (follow) listOf("--follow") else listOf())
        return try {
            ProcessLog(startCommand(listOf("docker") + arguments + name, mergeErrors = true))
        } catch (e: CommandException) {
            throw DockerException(e.message.orEmpty())
        }
    }

    private fun docker(vararg arguments: String, timeout: Duration = COMMAND_TIMEOUT): String {
        val result = execute(arguments.asList(), timeout)
        if (!result.successful) throw DockerException(result.errors)
        return result.output
    }

    private fun execute(arguments: List<String>, timeout: Duration = COMMAND_TIMEOUT): CommandResult = try {
        runCommand(listOf("docker") + arguments, timeout)
    } catch (e: CommandException) {
        throw DockerException(e.message.orEmpty())
    }

    /** All errors say that something does not exist, none that Docker failed. */
    private val CommandResult.isNotFound get() = errors.lines().all { it.contains(NO_SUCH, ignoreCase = true) }

    private class ProcessLog(private val process: Process) : ContainerLog {
        override val lines: Sequence<String> = sequence {
            val reader = process.inputReader(Charsets.UTF_8)
            while (true) yield(reader.readLine() ?: break)
        }

        override fun close() {
            process.destroyForcibly()
        }
    }

    private object EmptyLog : ContainerLog {
        override val lines = emptySequence<String>()

        override fun close() = Unit
    }

    private companion object {
        val COMMAND_TIMEOUT: Duration = Duration.ofSeconds(30)
        val RUN_TIMEOUT: Duration = Duration.ofMinutes(1)
        val PRUNE_TIMEOUT: Duration = Duration.ofMinutes(5)
        const val SOURCE_LABEL = "org.opencontainers.image.source"
        const val NO_SUCH = "no such"
        const val SOCKET = "/var/run/docker.sock"
        const val MAX_ANSWER_BYTES = 256 * 1024
        val API_TIMEOUT: Duration = Duration.ofSeconds(5)
        val logger: Logger = LoggerFactory.getLogger(CliDockerClient::class.java)
    }
}
