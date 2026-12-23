package io.github.cptobvs.lootpanel.system

import java.time.Instant

/** The state of the server. */
interface SystemService {
    fun status(): SystemResponse

    fun usage(): List<BotUsage>
}

data class SystemResponse(
    val diskFreeBytes: Long,
    val diskTotalBytes: Long,
    /** Null if the operating system is not Linux. */
    val memoryAvailableBytes: Long?,
    val memoryTotalBytes: Long?,
    val botsRunning: Int,
    val botsTotal: Int,
    val lastBackupAt: Instant?,
    /** Nobody has changed the generated password yet, and it is still in a file on the server. */
    val initialPasswordInUse: Boolean,
)

data class BotUsage(val instanceId: String, val cpuPercent: Double, val memoryBytes: Long)
