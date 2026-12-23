package io.github.cptobvs.lootpanel.update

import io.github.cptobvs.lootpanel.backup.BackupService
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.writePrivateText
import io.github.cptobvs.lootpanel.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.useLines

/**
 * A container cannot replace itself, so this only leaves a file. A systemd unit on the server waits for it
 * and starts update.sh, which writes its progress to the same folder.
 */
@Service
class InstallationServiceImpl(private val backups: BackupService, properties: AppProperties) : InstallationService {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val folder = properties.dataDir.resolve("update")
    private val request = folder.resolve("request")
    private val state = folder.resolve("state")
    private val log = folder.resolve("log")

    override fun status() = InstallationResponse(currentState(), lastLines(log))

    @Synchronized
    override fun start() {
        when (currentState()) {
            InstallationState.UNAVAILABLE -> throw ConflictException("Run install.sh on the server once")
            InstallationState.REQUESTED, InstallationState.RUNNING -> throw ConflictException("Already in progress")
            else -> Unit
        }
        backups.create()
        logger.info("Requesting the installation of the newest version")
        request.writePrivateText("")
    }

    private fun currentState(): InstallationState {
        if (!state.exists()) return InstallationState.UNAVAILABLE
        if (request.exists()) return InstallationState.REQUESTED
        val text = state.readText().trim()
        return InstallationState.entries.find { it.value == text } ?: InstallationState.READY
    }

    private fun lastLines(file: Path): List<String> {
        if (!file.exists()) return emptyList()
        return file.useLines { lines -> lines.map { it.replace(ANSI_COLOR, "") }.toList().takeLast(MAX_LINES) }
    }

    private companion object {
        const val MAX_LINES = 200
        val ANSI_COLOR = Regex("\u001B\\[[0-9;]*m")
    }
}
