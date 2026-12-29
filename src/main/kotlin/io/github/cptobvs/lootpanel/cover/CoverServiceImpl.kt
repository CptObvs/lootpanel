package io.github.cptobvs.lootpanel.cover

import io.github.cptobvs.lootpanel.common.BoundedMap
import io.github.cptobvs.lootpanel.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import java.net.URI
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.util.HexFormat
import java.util.concurrent.Semaphore
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempFile
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.moveTo
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes

/** Keeps pictures as files. An empty file means that there is none. */
@Service
class CoverServiceImpl(
    private val sources: List<CoverSource>,
    private val clock: Clock,
    builder: RestClient.Builder,
    properties: AppProperties,
) : CoverService {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val http = builder.build()
    private val folder = properties.dataDir.resolve("covers")

    /** Only games from this list are looked up, so strangers cannot make the server search for anything else. */
    private val games = BoundedMap<String, CoverRequest>(MAX_GAMES)

    /** The stores answer only a limited number of requests. */
    private val downloads = Semaphore(MAX_PARALLEL_DOWNLOADS)

    override fun pathFor(game: CoverRequest): String {
        val hash = MessageDigest.getInstance("SHA-256").digest("${game.store}|${game.title}".toByteArray())
        val id = HexFormat.of().formatHex(hash, 0, ID_BYTES)
        synchronized(games) { games[id] = game }
        return "/covers/$id"
    }

    override fun find(id: String): Cover? {
        val game = synchronized(games) { games[id] } ?: return null
        val file = folder.resolve(id)
        val content = if (isStored(id)) file.readBytes() else download(id, game)
        return content?.let { CoverType.of(it)?.let { type -> Cover(it, type) } }
    }

    private fun isStored(id: String): Boolean {
        val file = folder.resolve(id)
        if (!file.exists()) return false
        // New games often get their picture later.
        return file.fileSize() > 0 || file.getLastModifiedTime().toInstant() > clock.instant() - RETRY_AFTER
    }

    private fun download(id: String, game: CoverRequest): ByteArray? {
        downloads.acquire()
        try {
            val file = folder.resolve(id)
            if (isStored(id)) return file.readBytes() // Another request was faster.
            val content = sources.firstNotNullOfOrNull { it.find(game) }?.let(::fetch) ?: ByteArray(0)
            folder.createDirectories()
            // Each request has its own, as several may look for the same picture.
            createTempFile(folder, id, ".unfinished").apply { writeBytes(content) }.moveTo(file, ATOMIC_MOVE)
            return content
        } catch (e: RestClientException) {
            logger.debug("No picture for {}: {}", game.title, e.message)
            return null
        } finally {
            downloads.release()
        }
    }

    private fun fetch(address: String): ByteArray? {
        val uri = URI.create(address)
        if (uri.scheme != "https" || HOSTS.none { uri.host == it || uri.host.endsWith(".$it") }) return null
        val content = http.get().uri(uri).exchange { _, response ->
            if (response.statusCode.is2xxSuccessful) response.body.readNBytes(MAX_BYTES + 1) else null
        }
        return content?.takeIf { it.size <= MAX_BYTES && CoverType.of(it) != null }
    }

    private companion object {
        const val ID_BYTES = 16
        const val MAX_GAMES = 5000
        const val MAX_PARALLEL_DOWNLOADS = 3
        const val MAX_BYTES = 3 * 1024 * 1024
        val RETRY_AFTER: Duration = Duration.ofDays(3)
        val HOSTS = listOf("steamstatic.com", "epicgames.com", "gog-statics.com")
    }
}
