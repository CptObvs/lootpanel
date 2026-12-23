package io.github.cptobvs.lootpanel.console

import io.github.cptobvs.lootpanel.common.EventStream
import io.github.cptobvs.lootpanel.common.ServerSentEvent
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.instance.Instance
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.io.IOException
import java.io.Writer

@Service
class ConsoleServiceImpl(private val docker: DockerClient) : ConsoleService {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun stream(instance: Instance, tail: Int): EventStream {
        val log = docker.logs(instance.containerName, tail, follow = true)
        val stream = EventStream(onClose = log::close)
        Thread.ofVirtual().name("console-${instance.id}").start {
            try {
                val lines = log.lines.mapNotNull { TerminalText.clean(it, keepColors = true) }
                for (line in lines) {
                    if (!stream.send(ServerSentEvent(line))) break
                }
                stream.send(ServerSentEvent("", END_EVENT))
            } catch (e: IOException) {
                logger.debug("Console of {} was closed", instance.id, e)
            } finally {
                stream.complete()
            }
        }
        return stream
    }

    override fun export(instance: Instance, target: Writer) = readLines(instance, tail = null) { lines ->
        lines.forEach { target.appendLine(it) }
    }

    override fun recentLines(instance: Instance, count: Int) = readLines(instance, count) { it.toList() }

    private fun <T> readLines(instance: Instance, tail: Int?, read: (Sequence<String>) -> T): T =
        docker.logs(instance.containerName, tail, follow = false).use { log ->
            read(log.lines.mapNotNull { TerminalText.clean(it, keepColors = false) })
        }

    private companion object {
        const val END_EVENT = "end"
    }
}
