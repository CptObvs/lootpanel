package io.github.cptobvs.lootpanel.docker

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.convertValue
import tools.jackson.module.kotlin.readValue
import java.io.BufferedInputStream
import java.io.IOException
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.nio.file.Path

/** Asks the guard, which is the only part of LootPanel with access to Docker. */
class GuardClient(private val socket: Path, private val json: JsonMapper) : DockerClient {
    override fun version(): String = json.convertValue(ask(GuardOperation.VERSION))

    override fun containerNames(): Set<String> = json.convertValue(ask(GuardOperation.CONTAINER_NAMES))

    override fun buildCacheBytes(): Long = json.convertValue(ask(GuardOperation.BUILD_CACHE_BYTES))

    override fun deleteBuildCache() {
        ask(GuardOperation.DELETE_BUILD_CACHE)
    }

    override fun deleteOldPanelImages() {
        ask(GuardOperation.DELETE_OLD_PANEL_IMAGES)
    }

    override fun findImage(image: String): LocalImage? =
        ask(GuardRequest(GuardOperation.FIND_IMAGE, image = image))?.let { json.convertValue(it) }

    override fun pull(image: String) {
        ask(GuardRequest(GuardOperation.PULL, image = image))
    }

    override fun run(spec: ContainerSpec) {
        ask(GuardRequest(GuardOperation.RUN, spec = spec))
    }

    override fun stop(name: String) {
        ask(GuardOperation.STOP, name)
    }

    override fun remove(name: String) {
        ask(GuardOperation.REMOVE, name)
    }

    override fun deleteFolder(name: String) {
        ask(GuardOperation.DELETE_FOLDER, name)
    }

    override fun setFolderAside(name: String) {
        ask(GuardOperation.SET_FOLDER_ASIDE, name)
    }

    override fun deleteOldFolders() {
        ask(GuardOperation.DELETE_OLD_FOLDERS)
    }

    override fun setAsideBytes(): Long = json.convertValue(ask(GuardOperation.SET_ASIDE_BYTES))

    override fun folderSize(name: String): Long = json.convertValue(ask(GuardOperation.FOLDER_SIZE, name))

    override fun readDropHistory(name: String): String? =
        ask(GuardOperation.READ_DROP_HISTORY, name)?.let { json.convertValue(it) }

    override fun inspect(names: Collection<String>): Map<String, ContainerState> =
        if (names.isEmpty()) {
            emptyMap()
        } else {
            json.convertValue(
                ask(GuardRequest(GuardOperation.INSPECT, names.toList())),
            )
        }

    override fun stats(names: Collection<String>): Map<String, ContainerStats> =
        if (names.isEmpty()) emptyMap() else json.convertValue(ask(GuardRequest(GuardOperation.STATS, names.toList())))

    override fun logs(name: String, tail: Int?, follow: Boolean): ContainerLog {
        val request = GuardRequest(GuardOperation.LOGS, listOf(name), tail = tail, follow = follow)
        val connection = Connection()
        try {
            connection.send(request)
        } catch (e: DockerException) {
            connection.close()
            throw e
        }
        return connection
    }

    private fun ask(operation: GuardOperation, vararg names: String) = ask(GuardRequest(operation, names.asList()))

    private fun ask(request: GuardRequest): JsonNode? = Connection().use { it.send(request) }

    private inner class Connection : ContainerLog {
        private val channel = try {
            SocketChannel.open(UnixDomainSocketAddress.of(socket))
        } catch (e: IOException) {
            throw DockerException("The guard cannot be reached: ${e.message}")
        }
        private val input = BufferedInputStream(Channels.newInputStream(channel))

        fun send(request: GuardRequest): JsonNode? {
            val response = try {
                channel.writeLine(json, request)
                json.readValue<GuardResponse>(input.readLimitedLine())
            } catch (e: IOException) {
                throw DockerException("The guard did not answer: ${e.message}")
            }
            response.error?.let { throw DockerException(it) }
            return response.result?.takeUnless { it.isNull }
        }

        override val lines: Sequence<String> = sequence {
            val reader = input.bufferedReader()
            while (true) yield(readLineOrNull(reader::readLine) ?: break)
        }

        /** Closing the connection is how a reader of the log stops. */
        private fun readLineOrNull(read: () -> String?): String? = try {
            read()
        } catch (_: IOException) {
            null
        }

        override fun close() = channel.close()
    }
}
