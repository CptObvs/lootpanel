package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributes
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/** The folders that bots keep their data in. */
@Component
class BotFiles(private val properties: AppProperties, private val json: JsonMapper) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun directory(instanceId: String): Path = properties.instancesDir.resolve(instanceId)

    fun createDirectory(instanceId: String, name: String): Path =
        directory(instanceId).resolve(name).createDirectories()

    /**
     * A file from the folder that the bot keeps its data in, or null if there is none that can be read.
     * The bot can write to this folder, so links to other files on the server are not followed.
     */
    fun readJson(instanceId: String, name: String): JsonNode? {
        val file = directory(instanceId).resolve(DATA_DIRECTORY).resolve(name)
        if (!Files.isRegularFile(file, NOFOLLOW_LINKS)) return null
        return try {
            val content = Files.newInputStream(file, READ, NOFOLLOW_LINKS).use { it.readNBytes(MAX_JSON_BYTES + 1) }
            if (content.size > MAX_JSON_BYTES) null else json.readTree(content)
        } catch (e: IOException) {
            logger.warn("Could not read {}: {}", file, e.message)
            null
        } catch (_: JacksonException) {
            null // The bot may be writing it right now.
        }
    }

    /** Ids of all bots that have a folder, including those that do not exist any more. */
    fun instanceIds(): Set<String> {
        if (!properties.instancesDir.exists()) return emptySet()
        return properties.instancesDir.listDirectoryEntries().filter { it.isDirectory(NOFOLLOW_LINKS) }
            .mapTo(mutableSetOf()) { it.name }
    }

    /** Size of everything that a bot has stored. Bots may write meanwhile, so files can vanish. */
    fun sizeOf(instanceId: String): Long {
        var bytes = 0L
        val folder = directory(instanceId)
        if (!folder.exists()) return bytes
        Files.walkFileTree(
            folder,
            object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                    bytes += attributes.size()
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, error: IOException) = FileVisitResult.CONTINUE
            },
        )
        return bytes
    }

    /** Does not follow links that a bot may have created. */
    @OptIn(ExperimentalPathApi::class)
    fun delete(instanceId: String) = directory(instanceId).deleteRecursively()

    companion object {
        /** Name of the folder below the one of the bot. */
        const val DATA_DIRECTORY = "data"
        private const val MAX_JSON_BYTES = 4 * 1024 * 1024
    }
}

/** Null if the value is missing, empty or no text. */
fun JsonNode.text(name: String): String? = path(name).stringValueOpt().orElse(null)?.ifEmpty { null }

fun readBotResource(name: String): String = ClassPathResource("bots/$name").getContentAsString(Charsets.UTF_8)
