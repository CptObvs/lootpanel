package io.github.cptobvs.lootpanel.docker

import io.github.cptobvs.lootpanel.config.AppProperties

const val BOT_NETWORK = "miner-isolated"

/** Builds the command line of `docker run`. Bots are third-party code, so they get few rights. */
object DockerRunArguments {
    private const val MAX_PROCESSES = 1024

    /** Enough to switch to an unprivileged user and to handle files in mounted folders. */
    private val CAPABILITIES = listOf("CHOWN", "DAC_OVERRIDE", "FOWNER", "SETGID", "SETUID")

    fun of(spec: ContainerSpec, settings: AppProperties.Bots): List<String> = buildList {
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
        option("--network", BOT_NETWORK)
        option("--security-opt", "no-new-privileges")
        option("--pids-limit", MAX_PROCESSES)
        option("--cap-drop", "ALL")
        CAPABILITIES.forEach { option("--cap-add", it) }
        spec.user?.let { option("--user", it) }
        spec.memoryLimit?.let { option("--memory", it.toBytes()) }
        spec.sharedMemory?.let { option("--shm-size", it.toBytes()) }
        spec.environment.forEach { (name, value) -> option("--env", "$name=$value") }
        spec.mounts.forEach { option("--volume", "${it.source}:${it.target}${if (it.readOnly) ":ro" else ""}") }
        spec.publishedPort?.let { option("--publish", "127.0.0.1:${it.hostPort}:${it.containerPort}") }
        add(spec.image)
        addAll(spec.command)
    }

    private fun MutableList<String>.option(name: String, value: Any) {
        add(name)
        add(value.toString())
    }
}
