package io.github.cptobvs.lootpanel.log

import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

data class LogEntry(val time: Instant, val level: String, val message: String)

/** Keeps the latest log messages in memory, so that admins can read them without access to the server. */
@Component
class RecentLog : AppenderBase<ILoggingEvent>() {
    private val entries = ArrayDeque<LogEntry>()

    @PostConstruct
    fun attach() {
        context = LoggerFactory.getILoggerFactory() as LoggerContext
        start()
        rootLogger().addAppender(this)
    }

    @PreDestroy
    fun detach() {
        rootLogger().detachAppender(this)
        stop()
    }

    /** Newest first. */
    @Synchronized
    fun entries(): List<LogEntry> = entries.reversed()

    /** Logback calls this for one message at a time. */
    override fun append(event: ILoggingEvent) {
        val cause = event.throwableProxy?.let { " (${it.className}: ${it.message})" }.orEmpty()
        add(LogEntry(event.instant, event.level.toString(), event.formattedMessage + cause))
    }

    @Synchronized
    private fun add(entry: LogEntry) {
        if (entries.size == MAX_ENTRIES) entries.removeFirst()
        entries.addLast(entry)
    }

    private fun rootLogger() = (context as LoggerContext).getLogger(Logger.ROOT_LOGGER_NAME)

    private companion object {
        const val MAX_ENTRIES = 300
    }
}

@Tag(name = "Admin")
@RestController
@RequestMapping("/admin/log")
class LogController(private val log: RecentLog) {
    /** The latest messages of the backend since its start, newest first. */
    @GetMapping
    fun getLog() = log.entries()
}
