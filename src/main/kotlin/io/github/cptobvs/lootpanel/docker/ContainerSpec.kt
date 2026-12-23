package io.github.cptobvs.lootpanel.docker

/**
 * What a bot may choose about its container. Everything else is fixed in [DockerRunArguments], so a request
 * to the guard cannot ask for more rights, other networks or folders outside of the bot's own.
 */
data class ContainerSpec(
    val name: String,
    val image: String,
    val command: List<String> = emptyList(),
    val environment: Map<String, String> = emptyMap(),
    val folders: List<BotFolder> = emptyList(),
    val files: List<BotFile> = emptyList(),
    /** Folders of the image that the bot has to write to, although nothing in them is worth keeping. */
    val temporaryFolders: List<String> = emptyList(),
    val publishedPort: PublishedPort? = null,
    /** Browsers crash with Docker's small default. */
    val sharedMemoryBytes: Long? = null,
    val memoryLimitBytes: Long? = null,
)

/** Something that the bot keeps, by its name within the folder of the bot. */
data class BotFolder(val name: String, val target: String)

/** A file that the bot can only read. */
data class BotFile(val name: String, val target: String, val content: String)

/** A port that is reachable from this machine only. */
data class PublishedPort(val hostPort: Int, val containerPort: Int)
