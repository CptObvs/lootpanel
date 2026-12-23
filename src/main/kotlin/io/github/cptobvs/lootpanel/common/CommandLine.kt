package io.github.cptobvs.lootpanel.common

import java.io.BufferedReader
import java.io.IOException
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class CommandException(message: String) : RuntimeException(message)

data class CommandResult(val exitCode: Int, val output: String, val errors: String) {
    val successful get() = exitCode == 0
}

/** Run a program and wait for it. Fails if it cannot be started or takes too long, but not because of its exit code. */
fun runCommand(
    command: List<String>,
    timeout: Duration,
    environment: Map<String, String> = emptyMap(),
): CommandResult {
    val process = startCommand(command, environment = environment)
    // Read both streams at once, a full pipe would block the command.
    val output = readAsync(process.inputReader(Charsets.UTF_8))
    val errors = readAsync(process.errorReader(Charsets.UTF_8))
    try {
        if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
            val name = command.take(2).joinToString(" ")
            throw CommandException("$name took longer than ${timeout.toSeconds()} seconds")
        }
        // Has to happen before destroyForcibly, which drops output that was not read yet.
        return CommandResult(process.exitValue(), output.join().trim(), errors.join().trim())
    } finally {
        process.destroyForcibly()
    }
}

fun startCommand(
    command: List<String>,
    mergeErrors: Boolean = false,
    environment: Map<String, String> = emptyMap(),
): Process = try {
    ProcessBuilder(command).redirectErrorStream(mergeErrors).apply { environment().putAll(environment) }.start()
} catch (e: IOException) {
    throw CommandException("Unable to run ${command.first()}: ${e.message}")
}

private fun readAsync(reader: BufferedReader): CompletableFuture<String> {
    val text = CompletableFuture<String>()
    Thread.ofVirtual().start {
        text.complete(
            try {
                reader.readText()
            } catch (_: IOException) {
                "" // The command was killed.
            },
        )
    }
    return text
}
