package io.github.cptobvs.lootpanel.docker

import org.slf4j.LoggerFactory
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.deleteIfExists

/** Does what the backend asks for, as far as [docker] allows it. */
class GuardServer(private val socket: Path, private val docker: DockerClient, private val json: JsonMapper) :
    Closeable {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val server: ServerSocketChannel

    init {
        socket.deleteIfExists() // from the last run
        server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(socket))
    }

    /** Let only this user connect. */
    fun allow(uid: Int) {
        Files.setPosixFilePermissions(socket, PosixFilePermissions.fromString("rw-------"))
        Files.setAttribute(socket, "unix:uid", uid)
    }

    /** Blocks until the server is closed. */
    fun serve() {
        while (server.isOpen) {
            val connection = try {
                server.accept()
            } catch (e: IOException) {
                if (server.isOpen) logger.warn("Could not accept a connection: {}", e.message)
                continue
            }
            Thread.ofVirtual().start { connection.use(::answer) }
        }
    }

    private fun answer(connection: SocketChannel) {
        try {
            val line = BufferedInputStream(Channels.newInputStream(connection)).readLimitedLine()
            val request = json.readValue<GuardRequest>(line)
            if (request.operation == GuardOperation.LOGS) return sendLog(request, connection)
            connection.writeLine(json, GuardResponse(result = json.valueToTree(execute(request))))
        } catch (e: DockerException) {
            refuse(connection, e.message)
        } catch (e: IllegalArgumentException) {
            refuse(connection, e.message)
        } catch (_: JacksonException) {
            refuse(connection, "The request is invalid")
        } catch (e: IOException) {
            logger.debug("A connection has failed", e)
        }
    }

    /** Null for operations without a result. */
    private fun execute(request: GuardRequest): Any? = when (request.operation) {
        GuardOperation.VERSION -> docker.version()
        GuardOperation.CONTAINER_NAMES -> docker.containerNames()
        GuardOperation.BUILD_CACHE_BYTES -> docker.buildCacheBytes()
        GuardOperation.DELETE_BUILD_CACHE -> docker.deleteBuildCache().let { null }
        GuardOperation.DELETE_OLD_PANEL_IMAGES -> docker.deleteOldPanelImages().let { null }
        GuardOperation.FIND_IMAGE -> docker.findImage(requireNotNull(request.image))
        GuardOperation.PULL -> docker.pull(requireNotNull(request.image)).let { null }
        GuardOperation.RUN -> docker.run(requireNotNull(request.spec)).let { null }
        GuardOperation.STOP -> docker.stop(request.name()).let { null }
        GuardOperation.REMOVE -> docker.remove(request.name()).let { null }
        GuardOperation.DELETE_FOLDER -> docker.deleteFolder(request.name()).let { null }
        GuardOperation.SET_FOLDER_ASIDE -> docker.setFolderAside(request.name()).let { null }
        GuardOperation.DELETE_OLD_FOLDERS -> docker.deleteOldFolders().let { null }
        GuardOperation.SET_ASIDE_BYTES -> docker.setAsideBytes()
        GuardOperation.FOLDER_SIZE -> docker.folderSize(request.name())
        GuardOperation.READ_DROP_HISTORY -> docker.readDropHistory(request.name())
        GuardOperation.INSPECT -> docker.inspect(request.names)
        GuardOperation.STATS -> docker.stats(request.names)
        GuardOperation.LOGS -> error("Has an answer of its own")
    }

    private fun sendLog(request: GuardRequest, connection: SocketChannel) {
        docker.logs(request.name(), request.tail, request.follow).use { log ->
            connection.writeLine(json, GuardResponse())
            // A quiet bot writes nothing, so only reading shows that nobody listens any more.
            Thread.ofVirtual().start {
                waitForEnd(connection)
                log.close()
            }
            log.lines.forEach { connection.writeText(it + "\n") }
        }
    }

    private fun waitForEnd(connection: SocketChannel) = try {
        val ignored = ByteBuffer.allocate(1)
        do {
            val count = connection.read(ignored.clear())
        } while (count >= 0)
    } catch (_: IOException) {
        // Closed as well.
    }

    private fun refuse(connection: SocketChannel, reason: String?) {
        logger.warn("Refused or failed: {}", reason)
        try {
            connection.writeLine(json, GuardResponse(error = reason ?: "Unknown error"))
        } catch (e: IOException) {
            logger.debug("Nobody waits for the answer", e)
        }
    }

    private fun GuardRequest.name() = names.single()

    override fun close() {
        server.close()
        socket.deleteIfExists()
    }
}
