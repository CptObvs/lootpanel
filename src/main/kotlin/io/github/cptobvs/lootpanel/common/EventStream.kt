package io.github.cptobvs.lootpanel.common

import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.CacheControl
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import java.io.IOException
import java.time.Duration
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

data class ServerSentEvent(val data: String, val name: String? = null) {
    fun format() = (name?.let { "event: $it\n" } ?: "") + "data: $data\n\n"
}

/** Hands events from the thread that creates them to the one that writes the response. */
class EventStream(private val onClose: () -> Unit = {}) {
    private val queue = ArrayBlockingQueue<Message>(CAPACITY)

    @Volatile
    private var closed = false

    /** Wait until there is room. Returns false when nobody reads any more. */
    fun send(event: ServerSentEvent): Boolean {
        while (!closed) {
            if (queue.offer(Message.Event(event), 1, TimeUnit.SECONDS)) return true
        }
        return false
    }

    /** Add the event if there is room. Disconnects readers that are too slow, so that they start over. */
    fun offer(event: ServerSentEvent) {
        if (!queue.offer(Message.Event(event))) closed = true
    }

    /** End the response after everything that was sent before. */
    fun complete() {
        while (!closed && !queue.offer(Message.End, 1, TimeUnit.SECONDS)) continue
    }

    /** End the response at once. */
    fun close() {
        closed = true
        queue.offer(Message.End) // Wakes up the one who waits for events.
    }

    /** Write the events until the stream ends or the browser disconnects. Blocks, which is cheap for virtual threads. */
    fun writeTo(response: HttpServletResponse) {
        response.contentType = MediaType.TEXT_EVENT_STREAM_VALUE
        response.characterEncoding = Charsets.UTF_8.name()
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().headerValue)
        response.setHeader("X-Accel-Buffering", "no") // for nginx
        val start = System.nanoTime()
        try {
            // Lets the browser know at once that it is connected.
            response.send(KEEPALIVE)
            while (!closed && System.nanoTime() - start < MAX_DURATION.toNanos()) {
                when (val message = queue.poll(KEEPALIVE_INTERVAL.toSeconds(), TimeUnit.SECONDS)) {
                    null -> response.send(KEEPALIVE)
                    is Message.Event -> response.send(message.event.format())
                    Message.End -> break
                }
            }
        } catch (_: IOException) {
            // The browser is gone.
        } finally {
            closed = true
            onClose()
        }
    }

    private fun HttpServletResponse.send(text: String) {
        outputStream.write(text.toByteArray())
        flushBuffer()
    }

    private sealed interface Message {
        data class Event(val event: ServerSentEvent) : Message

        data object End : Message
    }

    private companion object {
        const val CAPACITY = 256

        /** Proxies close quiet connections. A write is also the only way to notice that the browser is gone. */
        val KEEPALIVE_INTERVAL: Duration = Duration.ofSeconds(15)
        const val KEEPALIVE = ": keepalive\n\n"

        /** Browsers reconnect after this time, which checks again whether the user is still allowed to listen. */
        val MAX_DURATION: Duration = Duration.ofHours(1)
    }
}
