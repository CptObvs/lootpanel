package io.github.cptobvs.lootpanel.store

import org.springframework.web.client.RestClientException
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Asks a store only now and then. A failure is also kept for a moment, so that an outage does not hold up everyone. */
class Remembered<T>(private val clock: Clock, private val ask: () -> T) {
    private var answer: Result<T>? = null
    private var until: Instant = Instant.MIN

    @Synchronized
    fun get(): T {
        val now = clock.instant()
        val known = answer?.takeIf { now < until } ?: try {
            Result.success(ask()).also { until = now + KEEP }
        } catch (e: RestClientException) {
            Result.failure<T>(e).also { until = now + PAUSE }
        }
        answer = known
        return known.getOrThrow()
    }

    private companion object {
        val KEEP: Duration = Duration.ofMinutes(15)
        val PAUSE: Duration = Duration.ofMinutes(1)
    }
}
