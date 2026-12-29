package io.github.cptobvs.lootpanel.docker

import tools.jackson.databind.JsonNode
import java.time.Instant
import kotlin.math.pow

/** Formats for `docker --format` and the matching parsers. */
object DockerOutput {
    private const val SEPARATOR = "|"
    private const val BINARY_BASE = 1024.0
    private const val DECIMAL_BASE = 1000.0
    private const val UNIT_PREFIXES = "KMGT"
    private const val REVISION_LABEL = "org.opencontainers.image.revision"
    private val SIZE = Regex("""([\d.]+)\s*([$UNIT_PREFIXES]?)(i?)B""", RegexOption.IGNORE_CASE)

    const val STATE_FORMAT =
        "{{.Name}}$SEPARATOR{{.State.Status}}$SEPARATOR{{.State.ExitCode}}$SEPARATOR{{.RestartCount}}" +
            "$SEPARATOR{{.Image}}$SEPARATOR{{if .State.Health}}{{.State.Health.Status}}{{end}}"
    const val STATS_FORMAT = "{{.Name}}$SEPARATOR{{.CPUPerc}}$SEPARATOR{{.MemUsage}}"

    const val DISK_USAGE_FORMAT = "{{.Type}}$SEPARATOR{{.Size}}"
    private const val BUILD_CACHE = "Build Cache$SEPARATOR"

    /** Parse the line `Build Cache|1.2GB` among those of `docker system df`. */
    fun parseBuildCache(lines: String): Long =
        lines.lines().firstOrNull { it.startsWith(BUILD_CACHE) }?.let(SIZE::find)?.let(::parseSize) ?: 0

    fun parseState(line: String): ContainerState {
        val fields = line.split(SEPARATOR)
        val (name, status, exitCode, restartCount, imageId) = fields
        val phase = when (status) {
            "running" -> ContainerPhase.RUNNING
            "restarting" -> ContainerPhase.RESTARTING
            else -> ContainerPhase.STOPPED
        }
        val healthy = when (fields.last()) {
            "healthy" -> true
            "unhealthy" -> false
            else -> null
        }
        return ContainerState(name.removePrefix("/"), phase, exitCode.toInt(), restartCount.toInt(), imageId, healthy)
    }

    /** Parse e.g. `miner-1|1.25%|310.5MiB / 2GiB`. */
    fun parseStats(line: String): ContainerStats {
        val (name, cpu, memory) = line.trim().split(SEPARATOR)
        val sizes = SIZE.findAll(memory).map(::parseSize).toList()
        if (sizes.size != 2) throw DockerException("Docker reports no usage")
        return ContainerStats(name, cpu.removeSuffix("%").toDoubleOrNull() ?: 0.0, sizes.first(), sizes.last())
    }

    /**
     * What a container really needs, from Docker's API. Linux keeps files it has read in memory until someone else
     * needs the space, and `docker stats` counts most of them. Null if the numbers are missing.
     */
    fun parseMemory(stats: JsonNode): Long? {
        val memory = stats.path("memory_stats")
        val usage = memory.path("usage").asLong(0)
        val details = memory.path("stats")
        // The names with total_ are those of cgroup v1.
        val files = listOf("active_file", "inactive_file").sumOf {
            details.path("total_$it").asLong(details.path(it).asLong(0))
        }
        return (usage - files).takeIf { usage > 0 && it >= 0 }
    }

    /** Parse the JSON of `docker image inspect`. */
    fun parseImage(image: JsonNode) = LocalImage(
        id = image.path("Id").stringValue(),
        builtAt = Instant.parse(image.path("Created").stringValue()),
        revision = image.path("Config").path("Labels").path(REVISION_LABEL).stringValue("").ifEmpty { null },
        sizeBytes = image.path("Size").asLong(0),
    )

    private fun parseSize(match: MatchResult): Long {
        val (number, prefix, binary) = match.destructured
        val base = if (binary.isEmpty()) DECIMAL_BASE else BINARY_BASE
        val exponent = if (prefix.isEmpty()) 0 else UNIT_PREFIXES.indexOf(prefix, ignoreCase = true) + 1
        return (number.toDouble() * base.pow(exponent)).toLong()
    }
}
