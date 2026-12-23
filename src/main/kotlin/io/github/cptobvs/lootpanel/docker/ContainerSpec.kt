package io.github.cptobvs.lootpanel.docker

import org.springframework.util.unit.DataSize
import java.nio.file.Path

/** What `docker run` needs to know about a container. */
data class ContainerSpec(
    val name: String,
    val image: String,
    val command: List<String> = emptyList(),
    /** Null for the one from the image. */
    val user: String? = null,
    val environment: Map<String, String> = emptyMap(),
    val mounts: List<Mount> = emptyList(),
    val publishedPort: PublishedPort? = null,
    /** Browsers crash with Docker's small default. */
    val sharedMemory: DataSize? = null,
    val memoryLimit: DataSize? = null,
)

data class Mount(val source: Path, val target: String, val readOnly: Boolean = false)

/** A port that is reachable from this machine only. */
data class PublishedPort(val hostPort: Int, val containerPort: Int)
