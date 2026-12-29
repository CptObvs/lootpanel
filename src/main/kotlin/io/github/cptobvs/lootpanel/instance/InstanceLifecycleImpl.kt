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
) : InstanceLifecycle {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** Instances with a task in the background. Others in a transitional state were interrupted. */
    private val busy = ConcurrentHashMap.newKeySet<String>()

    override fun start(id: String) = start(id, loginStore = null)

    override fun resume(id: String) = start(id, loginStore = null, isResumed = true)

    private fun start(id: String, loginStore: GameStore?, isResumed: Boolean = false): Instance {
        // One after the other, otherwise two bots could get the same port.
        val instance = synchronized(ports) {
            transition(id, STOPPED) {
                // Its owner may have stopped it meanwhile.
                if (isResumed && !it.waitsForDrops) throw ConflictException("The bot is ${it.status.value}")
                it.markAsStarting(clock.instant(), allocatePort(it), loginStore)
                // As with restarts, only the owner extends the time.
                if (!isResumed) it.expiresAt = settings.get().expiryFrom(clock.instant())
            }
        }
        inBackground(instance) { launch(instance) }
        return instance
    }

    override fun stop(id: String): Instance {
        val instance = transition(id, RUNNING, STOPPED) {
            if (it.status == STOPPED && !it.waitsForDrops) throw ConflictException("The bot is ${it.status.value}")
            // The container of a waiting bot has already stopped.
            if (it.status == RUNNING) it.status = STOPPING
            it.waitsForDrops = false
        }
        if (instance.status == STOPPING) inBackground(instance) { if (halt(instance)) finishStop(id) }
        return instance
    }

    override fun restart(id: String) = restart(id, loginStore = null)

    private fun restart(id: String, loginStore: GameStore?): Instance {
        val instance = transition(id, RUNNING) { it.status = STOPPING }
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
        changeIfUnchanged(observed) { it.waitsForDrops = false } ?: return
        events.publishEvent(UserNotification(observed.userId, notification))
    }

    override fun pause(observed: Instance) {
        val stopping = changeIfUnchanged(observed) {
            it.status = STOPPING
            // Already now, in case the server is restarted meanwhile.
            it.waitsForDrops = true
        } ?: return
        inBackground(stopping) { if (halt(stopping)) finishStop(stopping.id, waitsForDrops = true) }
    }

    private fun stopAndTell(observed: Instance, error: String?, notification: Notification) {
        val stopping = changeIfUnchanged(observed) { it.status = STOPPING } ?: return
        inBackground(stopping) {
            if (halt(stopping)) {
                finishStop(stopping.id, error)
                events.publishEvent(UserNotification(stopping.userId, notification))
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
                it.markAsStopped(clock.instant(), if (it.waitsForDrops) null else INTERRUPTED, it.waitsForDrops)
            }
        }
    }

    private fun launch(instance: Instance) {
        try {
            val bot = bots[instance.type]
            fetchImage(bot, mayUpdate = instance.loginStore == null)
            docker.run(bot.prepare(instance).copy(memoryLimitBytes = memoryLimit()?.toBytes()))
            outdatedBots.refresh()
        } catch (e: Exception) {
            logger.warn("Could not start instance {}: {}", instance.id, e.message)
            removeLeftovers(instance)
            transition(instance.id, STARTING) {
                it.markAsStopped(clock.instant(), "Could not start: ${e.message}", it.waitsForDrops)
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

    /** Whoever blocks a user stops the running bots, but not those that are just starting. */
    private fun stopIfOwnerIsBlocked(instance: Instance) {
        if (users.findByIdOrNull(instance.userId)?.blocked != true) return
        val stopping = changeIfUnchanged(instances.findByIdOrNull(instance.id) ?: return) { it.status = STOPPING }
        if (stopping != null && halt(stopping)) finishStop(instance.id)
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
    private fun fetchImage(bot: Bot, mayUpdate: Boolean) {
        val exists = docker.findImage(bot.image) != null
        if (exists && !(mayUpdate && bot.updatesOnStart && properties.bots.pullOnStart)) return
        try {
            docker.pull(bot.image)
        } catch (e: DockerException) {
            if (!exists) throw e
            logger.warn("Could not update {}, using the existing image: {}", bot.image, e.message)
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
            it.lastError = "Could not stop: ${e.message}"
        }
        false
    }

    private fun finishStop(id: String, error: String? = null, waitsForDrops: Boolean = false) {
        transition(id, STOPPING) { it.markAsStopped(clock.instant(), error, waitsForDrops) }
        logger.info("Stopped instance {}", id)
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
            val instance = instances.findLockedById(id) ?: throw NoSuchElementException()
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
        const val INTERRUPTED = "The server was restarted meanwhile. Start the bot again."
    }
}
