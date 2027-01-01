package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.bot.Bot
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import io.github.cptobvs.lootpanel.instance.InstanceStatus.RUNNING
import io.github.cptobvs.lootpanel.instance.InstanceStatus.STARTING
import io.github.cptobvs.lootpanel.instance.InstanceStatus.STOPPED
import io.github.cptobvs.lootpanel.instance.InstanceStatus.STOPPING
import io.github.cptobvs.lootpanel.notification.BotCrashed
import io.github.cptobvs.lootpanel.notification.BotExpired
import io.github.cptobvs.lootpanel.notification.Notification
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.settings.SettingsService
import io.github.cptobvs.lootpanel.system.ServerMemory
import io.github.cptobvs.lootpanel.user.UserRepository
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.core.task.AsyncTaskExecutor
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.util.unit.DataSize
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap

/**
 * Each change of a state locks its row, so the state cannot change between check and update.
 * Docker is never called within a transaction.
 */
@Service
class InstanceLifecycleImpl(
    private val instances: InstanceRepository,
    private val users: UserRepository,
    private val bots: Bots,
    private val docker: DockerClient,
    private val ports: PortAllocator,
    private val outdatedBots: OutdatedBots,
    private val transaction: TransactionTemplate,
    private val events: ApplicationEventPublisher,
    private val applicationTaskExecutor: AsyncTaskExecutor,
    private val clock: Clock,
    private val settings: SettingsService,
    private val properties: AppProperties,
    private val memory: ServerMemory,
    private val storeLogins: StoreLogins,
) : InstanceLifecycle {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** Instances with a task in the background. Others in a transitional state were interrupted. */
    private val busy = ConcurrentHashMap.newKeySet<String>()

    override fun start(id: String) = start(id, loginStore = null)

    override fun resume(id: String) {
        try {
            val _ = start(id, loginStore = null, isResumed = true)
        } catch (_: ConflictException) {
            // Its owner was faster, or the server has no memory left. Then the next check tries again.
        }
    }

    private fun start(id: String, loginStore: GameStore?, isResumed: Boolean = false): Instance {
        // One after the other, otherwise two bots could get the same port.
        val instance = synchronized(ports) {
            if (!memory.hasRoom(instances.countByStatus(STARTING).toInt())) {
                throw ConflictException("The server has no memory left for another bot. Try again later.")
            }
            transition(id, STOPPED) {
                // Its owner may have stopped it meanwhile.
                if (isResumed && !it.startsByItself) throw ConflictException("The bot is ${it.status.value}")
                it.markAsStarting(clock.instant(), allocatePort(it), loginStore)
                // As with restarts, only the owner extends the time. Bots that LootPanel has created have none yet.
                if (!isResumed || it.expiresAt == null) it.expiresAt = settings.get().expiryFrom(clock.instant())
                if (!isResumed) it.retries = 0
            }
        }
        if (!isResumed) storeLogins.askAgain(id)
        inBackground(instance) { launch(instance) }
        return instance
    }

    override fun stop(id: String): Instance {
        var wasRunning = false
        val instance = transition(id, RUNNING, STOPPED, STOPPING) {
            wasRunning = it.status == RUNNING
            val startsAgain = it.startsByItself || it.retryAt != null
            if (!wasRunning && !startsAgain) throw ConflictException("The bot is ${it.status.value}")
            // The container of the others has already stopped, or is about to.
            if (wasRunning) it.status = STOPPING else it.lastError = null
            it.waitsForDrops = false
            it.retryAt = null
        }
        if (wasRunning) {
            inBackground(instance) {
                if (halt(instance)) {
                    val _ = finishStop(id)
                }
            }
        }
        return instance
    }

    override fun restart(id: String) = restart(id, loginStore = null)

    private fun restart(id: String, loginStore: GameStore?): Instance {
        val instance = transition(id, RUNNING) { it.status = STOPPING }
        storeLogins.askAgain(id)
        inBackground(instance) {
            if (halt(instance)) {
                val starting = transition(id, STOPPING) {
                    it.markAsStarting(clock.instant(), it.port, loginStore)
                    // Bots also restart by themselves, so only their owner extends the time.
                    if (it.expiresAt == null) it.expiresAt = settings.get().expiryFrom(clock.instant())
                }
                launch(starting)
            }
        }
        return instance
    }

    override fun openLogin(id: String, store: GameStore) =
        if (instances.findByIdOrNull(id)?.status == STOPPED) start(id, store) else restart(id, store)

    override fun fail(observed: Instance, error: String) =
        stopAndTell(observed, error, BotCrashed(bots.nameOf(observed), error))

    override fun expire(observed: Instance) {
        val notification = BotExpired(bots.nameOf(observed))
        if (observed.status != STOPPED) return stopAndTell(observed, null, notification)
        // It was waiting, so its container has already stopped.
        changeIfUnchanged(observed) {
            it.waitsForDrops = false
            it.lastStoppedAt = clock.instant()
        } ?: return
        events.publishEvent(UserNotification(observed.userId, notification, observed.id))
    }

    override fun pause(observed: Instance) {
        val stopping = changeIfUnchanged(observed) {
            it.status = STOPPING
            // Already now, in case the server is restarted meanwhile.
            it.waitsForDrops = true
        } ?: return
        inBackground(stopping) {
            if (halt(stopping)) {
                val _ = finishStop(stopping.id, waitsForDrops = true)
            }
        }
    }

    private fun stopAndTell(observed: Instance, error: String?, notification: Notification) {
        val stopping = changeIfUnchanged(observed) {
            it.status = STOPPING
            // Until it has stopped, this only says that nobody has cancelled the next attempt.
            if (error != null) it.retryAt = clock.instant()
        } ?: return
        inBackground(stopping) {
            if (halt(stopping)) {
                val stopped = finishStop(stopping.id, error)
                val isOver = error == null || (stopped.lastError != null && stopped.retryAt == null)
                if (isOver) events.publishEvent(UserNotification(stopping.userId, notification, stopping.id))
            }
        }
    }

    override fun delete(id: String) {
        val previous = instances.findByIdOrNull(id)?.status ?: return
        // Keeps others from starting the bot meanwhile.
        val instance = transition(id, STOPPED, RUNNING) { it.status = STOPPING }
        busy += id
        try {
            docker.remove(instance.containerName)
            docker.deleteFolder(instance.containerName)
        } catch (e: DockerException) {
            transition(id, STOPPING) { it.status = previous }
            throw BadGatewayException("Docker could not remove the bot: ${e.message}")
        } finally {
            busy -= id
        }
        transaction.executeWithoutResult {
            instances.deleteById(id)
            events.publishEvent(InstanceDeleted(id, instance.userId))
        }
        logger.info("Deleted instance {}", id)
    }

    override fun reconcile(observed: Instance, isRunning: Boolean) {
        if (observed.id in busy) return
        changeIfUnchanged(observed) {
            if (isRunning) {
                it.status = RUNNING
                it.waitsForDrops = false
            } else {
                val error = if (it.waitsForDrops) null else INTERRUPTED
                // Its owner may have stopped it.
                val mayRetry = it.status == STARTING || it.retryAt != null
                it.markAsStopped(clock.instant(), error, it.waitsForDrops, mayRetry)
            }
        }
    }

    private fun launch(instance: Instance) {
        try {
            val bot = bots[instance.type]
            if (!bot.needsContainer(instance)) return sleepAtOnce(instance)
            fetchImage(bot, bot.imageOf(instance), mayUpdate = instance.loginStore == null)
            docker.run(bot.prepare(instance).copy(memoryLimitBytes = memoryLimit()?.toBytes()))
            outdatedBots.refresh()
        } catch (e: Exception) {
            logger.warn("Could not start instance {}: {}", instance.id, e.message)
            removeLeftovers(instance)
            val error = "Could not start: ${e.message}"
            val stopped = transition(instance.id, STARTING) {
                it.markAsStopped(clock.instant(), error, mayRetry = true)
            }
            // Otherwise its owner has just tried to start it.
            if (stopped.retries > 0 && !stopped.startsByItself) {
                val notification = BotCrashed(bots.nameOf(stopped), error)
                events.publishEvent(UserNotification(stopped.userId, notification, stopped.id))
            }
            return
        }
        transition(instance.id, STARTING) {
            it.status = RUNNING
            it.waitsForDrops = false
        }
        logger.info("Started {} instance {}", instance.type, instance.id)
        stopIfOwnerIsBlocked(instance)
    }

    /** LootPanel does everything for this bot itself, as long as it is on. */
    private fun sleepAtOnce(instance: Instance) {
        docker.remove(instance.containerName)
        transition(instance.id, STARTING) { it.markAsStopped(clock.instant(), waitsForDrops = true) }
        logger.info("Bot {} needs no container", instance.id)
    }

    /** Whoever blocks a user stops the running bots, but not those that are just starting. */
    private fun stopIfOwnerIsBlocked(instance: Instance) {
        if (users.findByIdOrNull(instance.userId)?.blocked != true) return
        val stopping = changeIfUnchanged(instances.findByIdOrNull(instance.id) ?: return) { it.status = STOPPING }
        if (stopping != null && halt(stopping)) {
            val _ = finishStop(instance.id)
        }
    }

    private fun memoryLimit() = settings.get().botMemoryMegabytes?.let { DataSize.ofMegabytes(it.toLong()) }

    /** After a timeout, Docker may still start the container, which nobody would notice. */
    private fun removeLeftovers(instance: Instance) = try {
        docker.remove(instance.containerName)
    } catch (e: DockerException) {
        logger.warn("Could not clean up after {}: {}", instance.id, e.message)
    }

    /**
     * An outdated image is better than none when the registry is not reachable.
     * Users who want to log in should not have to wait for an update.
     */
    private fun fetchImage(bot: Bot, image: String, mayUpdate: Boolean) {
        val exists = docker.findImage(image) != null
        if (exists && !(mayUpdate && bot.updatesOnStart && properties.bots.pullOnStart)) return
        try {
            docker.pull(image)
        } catch (e: DockerException) {
            if (!exists) throw e
            logger.warn("Could not update {}, using the existing image: {}", image, e.message)
        }
    }

    /** Stop the container. It stays until the next start, so that its output remains readable. */
    private fun halt(instance: Instance): Boolean = try {
        docker.stop(instance.containerName)
        true
    } catch (e: DockerException) {
        logger.warn("Could not stop instance {}: {}", instance.id, e.message)
        transition(instance.id, STOPPING) {
            it.status = RUNNING
            it.waitsForDrops = false
            it.retryAt = null
            it.lastError = "Could not stop: ${e.message}"
        }
        false
    }

    private fun finishStop(id: String, error: String? = null, waitsForDrops: Boolean = false): Instance {
        val stopped = transition(id, STOPPING) {
            // Without an attempt, its owner has stopped it meanwhile, and the error does not matter any more.
            val mayRetry = it.retryAt != null
            it.markAsStopped(clock.instant(), error.takeIf { mayRetry }, waitsForDrops, mayRetry)
        }
        logger.info("Stopped instance {}{}", id, stopped.retryAt?.let { ", next attempt at $it" }.orEmpty())
        return stopped
    }

    private fun allocatePort(instance: Instance): Int? {
        if (bots.find(instance.type)?.port == null) return null
        return ports.findFreePort(reserved = instances.findByStatusNot(STOPPED).mapNotNull { it.port }.toSet())
    }

    private fun inBackground(instance: Instance, task: () -> Unit) {
        busy += instance.id
        applicationTaskExecutor.execute {
            try {
                task()
            } finally {
                busy -= instance.id
            }
        }
    }

    private fun transition(id: String, vararg from: InstanceStatus, change: (Instance) -> Unit): Instance =
        transaction.execute {
            val instance = instances.findLockedById(id) ?: throw ConflictException("The bot was deleted")
            if (instance.status !in from) throw ConflictException("The bot is ${instance.status.value}")
            instance.also(change).also { events.publishEvent(InstanceChanged(it)) }
        }

    private fun changeIfUnchanged(observed: Instance, change: (Instance) -> Unit): Instance? = transaction.execute {
        instances.findLockedById(observed.id)
            ?.takeIf {
                it.status == observed.status &&
                    it.lastStartedAt == observed.lastStartedAt &&
                    it.expiresAt == observed.expiresAt
            }
            ?.also(change)
            ?.also { events.publishEvent(InstanceChanged(it)) }
    }

    private companion object {
        const val INTERRUPTED = "The server was restarted meanwhile."
    }
}
