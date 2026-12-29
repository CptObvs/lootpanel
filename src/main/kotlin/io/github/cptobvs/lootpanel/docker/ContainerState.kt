package io.github.cptobvs.lootpanel.docker

data class ContainerState(
    val name: String,
    val phase: ContainerPhase,
    val exitCode: Int,
    val restartCount: Int,
    val imageId: String,
    /** What the check of the image says. Null without one, and until it has an opinion. */
    val healthy: Boolean? = null,
)

enum class ContainerPhase {
    RUNNING,

    /** Crashed, Docker starts it again. */
    RESTARTING,
    STOPPED,
}

data class ContainerStats(val name: String, val cpuPercent: Double, val memoryBytes: Long, val memoryLimitBytes: Long)
