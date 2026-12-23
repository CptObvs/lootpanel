package io.github.cptobvs.lootpanel.proxy

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * The HTTP client reads the body in its own thread, and may still do so when it gives up on the bot.
 * Tomcat reuses the request afterwards, so closing waits for the current read and prevents further ones.
 */
class RequestBodyStream(body: InputStream) : FilterInputStream(body) {
    private val lock = ReentrantLock()
    private var closed = false

    override fun read(): Int = whileOpen { super.read() }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        whileOpen { super.read(buffer, offset, length) }

    override fun close() = lock.withLock { closed = true }

    private inline fun whileOpen(read: () -> Int): Int = lock.withLock {
        if (closed) throw IOException("The request is finished")
        read()
    }
}
