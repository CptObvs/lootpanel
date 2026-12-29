package io.github.cptobvs.lootpanel.check

import io.github.cptobvs.lootpanel.backup.BackupService
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import io.github.cptobvs.lootpanel.instance.CrashingBots
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.proxy.BotUiProperties
import io.github.cptobvs.lootpanel.system.SystemService
import io.github.cptobvs.lootpanel.update.UpdateService
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import org.springframework.util.unit.DataSize
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient
import java.time.Clock
import java.time.Duration

@Component
class DockerCheck(private val docker: DockerClient) : ServerCheck {
    override val id = CheckId.DOCKER

    override fun run() = try {
        CheckResult(CheckLevel.OK, names = listOf(docker.version()))
    } catch (e: DockerException) {
        CheckResult(CheckLevel.ERROR, error = e.message)
    }
}

@Component
class DatabaseCheck(private val jdbc: JdbcClient) : ServerCheck {
    override val id = CheckId.DATABASE

    override fun run(): CheckResult {
        val bytes = jdbc.sql("SELECT pg_database_size(current_database())").query(Long::class.java).single()
        return CheckResult(CheckLevel.OK, value = bytes)
    }
}

@Component
class DiskCheck(private val system: SystemService) : ServerCheck {
    override val id = CheckId.DISK

    override fun run() = measure(system.status().diskFreeBytes, warnBelow = LOW, failBelow = VERY_LOW)

    private companion object {
        val LOW: DataSize = DataSize.ofGigabytes(5)
        val VERY_LOW: DataSize = DataSize.ofGigabytes(1)
    }
}

@Component
class MemoryCheck(private val system: SystemService) : ServerCheck {
    override val id = CheckId.MEMORY

    override fun run() = system.status().memoryAvailableBytes
        ?.let { measure(it, warnBelow = LOW, failBelow = VERY_LOW) }
        ?: CheckResult(CheckLevel.UNKNOWN)

    private companion object {
        val LOW: DataSize = DataSize.ofMegabytes(400)
        val VERY_LOW: DataSize = DataSize.ofMegabytes(100)
    }
}

private fun measure(bytes: Long, warnBelow: DataSize, failBelow: DataSize): CheckResult {
    val level = when {
        bytes < failBelow.toBytes() -> CheckLevel.ERROR
        bytes < warnBelow.toBytes() -> CheckLevel.WARNING
        else -> CheckLevel.OK
    }
    return CheckResult(level, value = bytes)
}

/** Whether the sites that the bots need can be reached. Any answer will do, they often refuse programs. */
@Component
class InternetCheck(builder: RestClient.Builder) : ServerCheck {
    override val id = CheckId.INTERNET
    private val http = builder.build()

    override fun run(): CheckResult {
        val unreachable = SITES.filterNot(::isReachable)
        return CheckResult(if (unreachable.isEmpty()) CheckLevel.OK else CheckLevel.WARNING, unreachable)
    }

    private fun isReachable(host: String) = try {
        http.head().uri("https://{host}", host).exchange { _, _ -> true } == true
    } catch (_: ResourceAccessException) {
        false
    }

    private companion object {
        val SITES = listOf("id.twitch.tv", "store.epicgames.com", "store.steampowered.com", "github.com")
    }
}

@Component
class BackupCheck(private val backups: BackupService, private val clock: Clock) : ServerCheck {
    override val id = CheckId.BACKUP

    override fun run(): CheckResult {
        val last = backups.lastCreatedAt()
        val isRecent = last != null && last > clock.instant() - MAX_AGE
        return CheckResult(if (isRecent) CheckLevel.OK else CheckLevel.WARNING, value = last?.epochSecond)
    }

    private companion object {
        val MAX_AGE: Duration = Duration.ofDays(2)
    }
}

@Component
class PasswordCheck(private val system: SystemService) : ServerCheck {
    override val id = CheckId.PASSWORD

    override fun run() =
        CheckResult(if (system.status().initialPasswordInUse) CheckLevel.WARNING else CheckLevel.OK)
}

/** Whether users can open the web interfaces of their bots, e.g. to log in to a store. */
@Component
class BotUiCheck(private val properties: BotUiProperties) : ServerCheck {
    override val id = CheckId.BOT_UI

    override fun run() = CheckResult(if (properties.port == null) CheckLevel.WARNING else CheckLevel.OK)
}

/** Bots that crash or were stopped by an error, unless they start again by themselves. */
@Component
class BotsCheck(
    private val instances: InstanceRepository,
    private val crashingBots: CrashingBots,
    private val bots: Bots,
) : ServerCheck {
    override val id = CheckId.BOTS

    override fun run(): CheckResult {
        val broken = instances.findAllByOrderByCreatedAt()
            .filter {
                (it.lastError != null && it.retryAt == null) ||
                    (it.status == InstanceStatus.RUNNING && it.id in crashingBots)
            }
        return CheckResult(if (broken.isEmpty()) CheckLevel.OK else CheckLevel.WARNING, broken.map(bots::nameOf))
    }
}

/** Shows what the last search for updates has found. */
@Component
class UpdatesCheck(private val updates: UpdateService) : ServerCheck {
    override val id = CheckId.UPDATES

    override fun run(): CheckResult {
        val status = updates.status()
        val news = status.components.filter { it.newCommits.isNotEmpty() }.map { it.name } +
            status.images.filter { it.outdatedBots > 0 }.map { it.name }
        val error =
            status.components.firstNotNullOfOrNull { it.error } ?: status.images.firstNotNullOfOrNull { it.error }
        val level = when {
            news.isNotEmpty() -> CheckLevel.WARNING
            error != null || status.checkedAt == null -> CheckLevel.UNKNOWN
            else -> CheckLevel.OK
        }
        return CheckResult(level, news, error = error)
    }
}
