package io.github.cptobvs.lootpanel.update

import io.github.cptobvs.lootpanel.bot.Bot
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import io.github.cptobvs.lootpanel.docker.LocalImage
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceLifecycle
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.instance.OutdatedBots
import io.github.cptobvs.lootpanel.notification.UpdatesFound
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.settings.SettingsService
import io.github.cptobvs.lootpanel.user.Permission
import io.github.cptobvs.lootpanel.user.UserRepository
import io.github.cptobvs.lootpanel.user.UserRole
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.core.task.AsyncTaskExecutor
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

@Service
class UpdateServiceImpl(
    private val github: GitHubClient,
    private val docker: DockerClient,
    private val bots: Bots,
    private val outdatedBots: OutdatedBots,
    private val instances: InstanceRepository,
    private val lifecycle: InstanceLifecycle,
    private val users: UserRepository,
    private val events: ApplicationEventPublisher,
    private val applicationTaskExecutor: AsyncTaskExecutor,
    private val clock: Clock,
    private val settings: SettingsService,
    private val properties: AppProperties,
) : UpdateService {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val checking = AtomicBoolean()

    /** Lost with a restart of the backend, which is also how LootPanel itself is updated. */
    @Volatile private var lastCheck: Check? = null

    /** Versions that admins were told about, so that the daily check does not repeat itself. */
    private val announced = mutableSetOf<String>()

    override fun status(): UpdatesResponse {
        val check = lastCheck
        val outdated = findOutdated().groupingBy { it.type }.eachCount()
        return UpdatesResponse(
            checkedAt = check?.finishedAt,
            checking = checking.get(),
            components = check?.components
                ?: PanelComponent.entries.map { ComponentStatus(it.displayName, installedCommit(it)) },
            images = bots.all.map { bot ->
                ImageStatus(
                    minerType = bot.type,
                    name = bot.displayName,
                    image = bot.image,
                    builtAt = findImage(bot.image)?.builtAt,
                    outdatedBots = outdated[bot.type] ?: 0,
                    error = check?.imageErrors?.get(bot.type),
                )
            },
        )
    }

    override fun startCheck() {
        if (checking.compareAndSet(false, true)) applicationTaskExecutor.execute(::check)
    }

    @Scheduled(cron = "\${app.updates.cron}", zone = "\${app.bots.timezone}")
    fun checkRegularly() {
        if (!checking.compareAndSet(false, true)) return
        check()
        if (settings.get().restartOutdatedBots) restartOutdatedBots()
    }

    override fun restartOutdatedBots() = findOutdated().forEach {
        try {
            lifecycle.restart(it.id)
        } catch (_: ConflictException) {
            // Its owner has just stopped or restarted it.
        }
    }

    private fun check() {
        try {
            val components = PanelComponent.entries.map(::findNews)
            val imageErrors = bots.all.mapNotNull { bot -> download(bot)?.let { bot.type to it } }.toMap()
            outdatedBots.refresh()
            lastCheck = Check(clock.instant(), components, imageErrors)
            announceNews(components)
        } catch (e: Exception) {
            logger.error("The check for updates failed", e)
        } finally {
            checking.set(false)
        }
    }

    private fun findNews(component: PanelComponent): ComponentStatus {
        val commit = installedCommit(component) ?: return ComponentStatus(component.displayName, commit = null)
        return try {
            ComponentStatus(component.displayName, commit, github.commitsSince(component.repository, commit))
        } catch (e: GitHubException) {
            ComponentStatus(component.displayName, commit, error = e.message)
        }
    }

    /** Download the newest version of an image that is in use. Returns the error, if any. */
    private fun download(bot: Bot): String? {
        if (!properties.bots.pullOnStart || findImage(bot.image) == null) return null
        return try {
            docker.pull(bot.image)
            null
        } catch (e: DockerException) {
            e.message
        }
    }

    private fun announceNews(components: List<ComponentStatus>) {
        val versions = components.filter { it.newCommits.isNotEmpty() }
            .associate { it.name to it.newCommits.first().sha }
            .toMutableMap()
        if (!settings.get().restartOutdatedBots) {
            findOutdated().mapNotNull { bots.find(it.type) }.distinct().forEach { bot ->
                findImage(bot.image)?.let { versions[bot.displayName] = it.id }
            }
        }
        val news = versions.filter { (_, version) -> announced.add(version) }.keys.toList()
        if (news.isEmpty()) return
        users.findByRoleIn(UserRole.having(Permission.MANAGE_SERVER)).forEach {
            events.publishEvent(UserNotification(it.id, UpdatesFound(news)))
        }
    }

    private fun findOutdated(): List<Instance> =
        instances.findByStatus(InstanceStatus.RUNNING).filter { it.id in outdatedBots }

    private fun installedCommit(component: PanelComponent) = findImage(component.image)?.revision

    private fun findImage(image: String): LocalImage? = try {
        docker.findImage(image)
    } catch (e: DockerException) {
        logger.warn("Could not look up {}: {}", image, e.message)
        null
    }

    private class Check(
        val finishedAt: Instant,
        val components: List<ComponentStatus>,
        val imageErrors: Map<String, String>,
    )
}
