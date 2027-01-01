package io.github.cptobvs.lootpanel.instance

import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/** What bots have told, by instance. It only counts for the run in which they told it, and while they sleep after it. */
open class PerRun<T : Any> {
    private data class Known<T>(val startedAt: Instant?, val value: T)

    private val known = ConcurrentHashMap<String, Known<T>>()

    /** Null as long as the bot has not told anything. */
    operator fun get(instance: Instance): T? = known[instance.id]
        ?.takeIf {
            (instance.status == InstanceStatus.RUNNING || instance.isAsleep) &&
                it.startedAt == instance.lastStartedAt
        }
        ?.value

    /** Null if there is nothing any more. Returns whether something changed. */
    fun update(instance: Instance, value: T?): Boolean {
        val previous = get(instance)
        if (value == null) known.remove(instance.id) else known[instance.id] = Known(instance.lastStartedAt, value)
        return previous != value
    }
}
