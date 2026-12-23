package io.github.cptobvs.lootpanel.docker

import io.github.cptobvs.lootpanel.config.AppProperties
import java.nio.file.Path

/** Builds the command line of `docker run`. Bots are third-party code, so they get as few rights as possible. */
object DockerRunArguments {
    private const val MAX_PROCESSES = 1024

    /** What root needs to start a browser as another user, and to end it. Still far less than Docker's default. */
    private val ROOT_CAPABILITIES = listOf("CHOWN", "DAC_OVERRIDE", "KILL", "SETGID", "SETUID")

    /**
     * @param folder where the folders and files of the bot are
     * @param user see [DockerRules.userOf]
     */
    fun of(spec: ContainerSpec, folder: Path, user: BotUser, settings: AppProperties.Bots): List<String> = buildList {
        add("run")
        add("--detach")
        add("--init")
        option("--name", spec.name)
        option("--pull", "never")
        option("--restart", "unless-stopped")
        option("--stop-timeout", settings.stopTimeout.toSeconds())
        option("--log-driver", "json-file")
        option("--log-opt", "max-size=${settings.logMaxSize.toMegabytes()}m")
        option("--log-opt", "max-file=1")
        option("--network", spec.name)
        option("--security-opt", "no-new-privileges")
        option("--pids-limit", MAX_PROCESSES)
        option("--cap-drop", "ALL")
        option("--user", user)
        if (user == BotUser.ROOT) ROOT_CAPABILITIES.forEach { option("--cap-add", it) }
        spec.memoryLimitBytes?.let { option("--memory", it) }
        spec.sharedMemoryBytes?.let { option("--shm-size", it) }
        spec.environment.forEach { (name, value) -> option("--env", "$name=$value") }
        spec.folders.forEach { option("--volume", "${folder.resolve(it.name)}:${it.target}") }
        spec.files.forEach { option("--volume", "${folder.resolve(it.name)}:${it.target}:ro") }
        spec.temporaryFolders.forEach { option("--tmpfs", "$it:mode=1777") }
        spec.publishedPort?.let { option("--publish", "127.0.0.1:${it.hostPort}:${it.containerPort}") }
        add(spec.image)
        addAll(spec.command)
    }

    private fun MutableList<String>.option(name: String, value: Any) {
        add(name)
        add(value.toString())
    }
}
