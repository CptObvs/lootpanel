package io.github.cptobvs.lootpanel.common

import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Counts events per key within a time span, for a limited number of keys.
 * Does not count further than one above the limit, so that a flood of events needs no memory.
 */
class SlidingWindow(private val duration: Duration, private val limit: Int, private val clock: Clock) {
    private val eventsByKey = BoundedMap<String, ArrayDeque<Instant>>(MAX_KEYS)

    /** Record an event and return how many happened within the window, including this one. */
    @Synchronized
    fun add(key: String): Int {
        val now = clock.instant()
        val events = eventsByKey.getOrPut(key) { ArrayDeque() }
        while (events.isNotEmpty() && events.first() <= now - duration) events.removeFirst()
        events.addLast(now)
        if (events.size > limit + 1) events.removeFirst()
        return events.size
    }

    @Synchronized
    fun clear(key: String) {
        eventsByKey.remove(key)
    }

    private companion object {
        const val MAX_KEYS = 10_000
    }
}

/** Drops the least recently used entry when it is full. Not thread-safe. */
class BoundedMap<K, V>(private val maxEntries: Int) : LinkedHashMap<K, V>(INITIAL_CAPACITY, LOAD_FACTOR, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>) = size > maxEntries

    private companion object {
        const val INITIAL_CAPACITY = 16
        const val LOAD_FACTOR = 0.75f
        const val serialVersionUID = 1L
    }
}
