package io.github.cptobvs.lootpanel.docker

data class ContainerState(
    val name: String,
    val phase: ContainerPhase,
    val exitCode: Int,
    val restartCount: Int,
    val imageId: String,
)

enum class ContainerPhase {
    RUNNING,

    /** Crashed, Docker starts it again. */
    RESTARTING,
    STOPPED,
}

data class ContainerStats(val name: String, val cpuPercent: Double, val memoryBytes: Long, val memoryLimitBytes: Long)
