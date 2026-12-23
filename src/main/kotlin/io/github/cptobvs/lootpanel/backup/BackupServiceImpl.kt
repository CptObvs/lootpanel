package io.github.cptobvs.lootpanel.backup

import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.createPrivateFile
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.settings.SettingsService
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.locks.ReentrantLock
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.moveTo
import kotlin.io.path.name

@Service
class BackupServiceImpl(
    private val dump: DatabaseDump,
    private val panel: PanelRestart,
    private val settings: SettingsService,
    private val instances: InstanceService,
    private val clock: Clock,
    private val properties: AppProperties,
) : BackupService {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val folder = properties.dataDir.resolve("backups")
    private val lock = ReentrantLock()

    override fun list() = files().asReversed().map { it.toResponse() }

    override fun create() = exclusively { save().also { deleteOldest() }.toResponse() }

    @Scheduled(cron = "\${app.backup.cron}", zone = "\${app.bots.timezone}")
    fun createRegularly() {
        create()
    }

    /** Only finds what the folder contains, so a name can never lead out of it. */
    override fun find(name: String): Path =
        files().find { it.name == name } ?: throw NotFoundException("Backup not found")

    override fun delete(name: String) = exclusively { find(name).deleteExisting() }

    override fun restore(name: String) = exclusively {
        val source = find(name)
        // The backup may not know the bots of today, and nobody could stop them any more.
        instances.stopAllAndWait()
        save()
        try {
            dump.restore(source)
        } catch (e: DumpException) {
            throw BadGatewayException("Could not restore the backup: ${e.message}")
        }
        logger.warn("Restored the backup {}", name)
        // Updates the tables if the backup is from an older version, and forgets everything in memory.
        panel.restart()
    }

    override fun lastCreatedAt(): Instant? = files().lastOrNull()?.getLastModifiedTime()?.toInstant()

    private fun save(): Path {
        val time = LocalDateTime.ofInstant(clock.instant(), properties.bots.timezone)
        val target = folder.resolve("$PREFIX${NAME_FORMAT.format(time)}$SUFFIX")
        val unfinished = folder.resolve("unfinished").createPrivateFile()
        try {
            dump.save(unfinished)
        } catch (e: DumpException) {
            logger.error("Could not save the database: {}", e.message)
            throw BadGatewayException("Could not save the database: ${e.message}")
        }
        unfinished.moveTo(target, StandardCopyOption.REPLACE_EXISTING)
        logger.info("Saved the database to {}", target)
        return target
    }

    private fun deleteOldest() = files().dropLast(settings.get().backupsToKeep).forEach { it.deleteExisting() }

    private fun <T> exclusively(action: () -> T): T {
        if (!lock.tryLock()) throw ConflictException("Another backup is in progress")
        try {
            return action()
        } finally {
            lock.unlock()
        }
    }

    /** Oldest first, as the names sort by date. */
    private fun files(): List<Path> =
        if (folder.exists()) folder.listDirectoryEntries("$PREFIX*$SUFFIX").sorted() else emptyList()

    private fun Path.toResponse() = BackupResponse(name, getLastModifiedTime().toInstant(), fileSize())

    private companion object {
        const val PREFIX = "lootpanel-"
        const val SUFFIX = ".sql"
        val NAME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
    }
}
