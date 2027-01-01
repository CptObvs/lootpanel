package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.READ
import java.time.Instant
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/** Reads the folders that bots keep their data in. Only the guard may change them. */
@Component
class BotFiles(private val properties: AppProperties, private val json: JsonMapper) {
    fun directory(instanceId: String): Path = properties.instancesDir.resolve(instanceId)

    /**
     * A file from the folder that the bot keeps its data in, or null if there is none that can be read.
     * The bot can write to this folder, so links to other files on the server are not followed.
     */
    fun read(instanceId: String, name: String): ByteArray? =
        readLimited(directory(instanceId).resolve(DATA_DIRECTORY).resolve(name))

    /** Like [read], and null if it is no valid JSON. */
    fun readJson(instanceId: String, name: String): JsonNode? {
        val content = read(instanceId, name) ?: return null
        return try {
            json.readTree(content)
        } catch (_: JacksonException) {
            null // The bot may be writing it right now.
        }
    }

    /** When the bot has last written a file of its data folder, null if there is none. */
    fun modifiedAt(instanceId: String, name: String): Instant? = try {
        val file = directory(instanceId).resolve(DATA_DIRECTORY).resolve(name)
        Files.getLastModifiedTime(file, NOFOLLOW_LINKS).toInstant()
    } catch (_: IOException) {
        null
    }

    /** Ids of all bots that have a folder, including those that do not exist any more. */
    fun instanceIds(): Set<String> {
        if (!properties.instancesDir.exists()) return emptySet()
        return properties.instancesDir.listDirectoryEntries().filter { it.isDirectory(NOFOLLOW_LINKS) }
            .mapTo(mutableSetOf()) { it.name }
    }

    companion object {
        /** Name of the folder below the one of the bot. */
        const val DATA_DIRECTORY = "data"
        private const val MAX_BYTES = 5 * 1024 * 1024
        private val logger = LoggerFactory.getLogger(BotFiles::class.java)

        /** Null if it is too large, a link or no file at all. */
        fun readLimited(file: Path): ByteArray? {
            if (!Files.isRegularFile(file, NOFOLLOW_LINKS)) return null
            return try {
                Files.newInputStream(file, READ, NOFOLLOW_LINKS).use { it.readNBytes(MAX_BYTES + 1) }
                    .takeIf { it.size <= MAX_BYTES }
            } catch (e: IOException) {
                logger.warn("Could not read {}: {}", file, e.message)
                null
            }
        }
    }
}

/** Null if the value is missing, empty or no text. */
fun JsonNode.text(name: String): String? = path(name).stringValueOpt().orElse(null)?.ifEmpty { null }

fun readBotResource(name: String): String = ClassPathResource("bots/$name").getContentAsString(Charsets.UTF_8)
