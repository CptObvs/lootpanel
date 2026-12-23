package io.github.cptobvs.lootpanel.check

import io.github.cptobvs.lootpanel.notification.ServerProblems
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.user.Permission
import io.github.cptobvs.lootpanel.user.UserRepository
import io.github.cptobvs.lootpanel.user.UserRole
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.core.task.AsyncTaskExecutor
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@Service
class CheckServiceImpl(
    private val checks: List<ServerCheck>,
    private val users: UserRepository,
    private val events: ApplicationEventPublisher,
    private val applicationTaskExecutor: AsyncTaskExecutor,
) : CheckService {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** Problems that admins were told about, so that they are not told every day. */
    private var announced = emptySet<CheckId>()

    override fun runAll(): List<CheckResponse> = checks
        .map { check ->
            CompletableFuture.supplyAsync({ run(check) }, applicationTaskExecutor)
                .completeOnTimeout(CheckResult(CheckLevel.UNKNOWN), TIMEOUT.toSeconds(), TimeUnit.SECONDS)
                .thenApply { CheckResponse(check.id, it.level, it.names, it.value, it.error) }
        }
        .map { it.join() }
        .sortedWith(compareBy(CheckResponse::level, CheckResponse::id))

    @Scheduled(cron = "\${app.checks.cron}", zone = "\${app.bots.timezone}")
    fun runRegularly() {
        val problems = runAll()
            .filter { it.id in URGENT && it.level in setOf(CheckLevel.ERROR, CheckLevel.WARNING) }
            .mapTo(mutableSetOf()) { it.id }
        val news = problems - announced
        announced = problems
        if (news.isEmpty()) return
        logger.warn("Problems with the server: {}", news)
        val notification = ServerProblems(news.map { it.value })
        users.findByRoleIn(UserRole.having(Permission.MANAGE_SERVER)).forEach {
            events.publishEvent(UserNotification(it.id, notification))
        }
    }

    private fun run(check: ServerCheck) = try {
        check.run()
    } catch (e: Exception) {
        logger.warn("The check {} failed: {}", check.id, e.message)
        CheckResult(CheckLevel.UNKNOWN, error = e.message)
    }

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(20)

        /** Bots and updates have notifications of their own. */
        val URGENT = setOf(CheckId.DOCKER, CheckId.DATABASE, CheckId.DISK, CheckId.MEMORY, CheckId.BACKUP)
    }
}
