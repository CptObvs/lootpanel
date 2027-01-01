package io.github.cptobvs.lootpanel.system

import io.github.cptobvs.lootpanel.backup.BackupService
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.user.InitialPasswordFile
import org.springframework.stereotype.Service
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText

@Service
class SystemServiceImpl(
    private val instances: InstanceRepository,
    private val backup: BackupService,
    private val initialPassword: InitialPasswordFile,
    private val docker: DockerClient,
    private val properties: AppProperties,
) : SystemService {
    init {
        properties.dataDir.createDirectories()
    }

    override fun status(): SystemResponse {
        val disk = Files.getFileStore(properties.dataDir)
        return SystemResponse(
            diskFreeBytes = disk.usableSpace,
            diskTotalBytes = disk.totalSpace,
            memoryAvailableBytes = readMemory("MemAvailable"),
            memoryTotalBytes = readMemory("MemTotal"),
            botsRunning = instances.countByStatus(InstanceStatus.RUNNING).toInt(),
            botsTotal = instances.count().toInt(),
            lastBackupAt = backup.lastCreatedAt(),
            initialPasswordInUse = initialPassword.path.exists(),
        )
    }

    override fun usage(): List<BotUsage> {
        val running = instances.findByStatus(InstanceStatus.RUNNING).associateBy { it.containerName }
        val stats = try {
            docker.stats(running.keys)
        } catch (e: DockerException) {
            throw BadGatewayException("Docker does not report the usage: ${e.message}")
        }
        return stats.values.map { BotUsage(running.getValue(it.name).id, it.cpuPercent, it.memoryBytes) }
    }

    companion object {
        /** Describes the whole server even inside a container, unlike the numbers of the JVM. */
        private val MEMORY_INFO = Path.of("/proc/meminfo")
        private const val KILOBYTE = 1024L

        /** In bytes, null where there is no such file. */
        fun readMemory(name: String): Long? =
            if (MEMORY_INFO.exists()) parseMemory(MEMORY_INFO.readText(), name) else null

        /** Find e.g. `MemTotal:  2048 kB`. */
        fun parseMemory(info: String, name: String): Long? =
            Regex("^$name:\\s+(\\d+) kB$", RegexOption.MULTILINE).find(info)?.let {
                it.groupValues[1].toLong() *
                    KILOBYTE
            }
    }
}
