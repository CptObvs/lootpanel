package io.github.cptobvs.lootpanel.docker

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel

/**
 * The backend sends one request per connection, as a line of JSON. The guard answers with another line.
 * After the one for [LOGS][GuardOperation.LOGS], the output of the bot follows as plain text.
 */
data class GuardRequest(
    val operation: GuardOperation,
    val names: List<String> = emptyList(),
    val image: String? = null,
    val spec: ContainerSpec? = null,
    val tail: Int? = null,
    val follow: Boolean = false,
)

/** The functions of [DockerClient]. */
enum class GuardOperation {
    VERSION,
    CONTAINER_NAMES,
    BUILD_CACHE_BYTES,
    DELETE_BUILD_CACHE,
    DELETE_OLD_PANEL_IMAGES,
    FIND_IMAGE,
    PULL,
    RUN,
    STOP,
    REMOVE,
    DELETE_FOLDER,
    SET_FOLDER_ASIDE,
    DELETE_OLD_FOLDERS,
    SET_ASIDE_BYTES,
    FOLDER_SIZE,
    READ_DROP_HISTORY,
    INSPECT,
    STATS,
    LOGS,
}

data class GuardResponse(val error: String? = null, val result: JsonNode? = null)

/** Enough for the largest file that the guard reads. */
private const val MAX_LINE_BYTES = 8 * 1024 * 1024

internal fun SocketChannel.writeLine(json: JsonMapper, value: Any) = writeText(json.writeValueAsString(value) + "\n")

internal fun SocketChannel.writeText(text: String) {
    val buffer = ByteBuffer.wrap(text.toByteArray())
    while (buffer.hasRemaining()) write(buffer)
}

/** Reads byte by byte from a buffered stream, so that a line without an end cannot fill the memory. */
internal fun InputStream.readLimitedLine(): ByteArray {
    val line = ByteArrayOutputStream()
    while (true) {
        val byte = read()
        if (byte == '\n'.code) return line.toByteArray()
        if (byte < 0) throw IOException("The connection was closed")
        if (line.size() == MAX_LINE_BYTES) throw IOException("The message is too long")
        line.write(byte)
    }
}
