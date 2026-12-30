package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component
import java.time.Instant

/** Since when running points miners get no points, although one of their streamers is live. */
@Component
class IdleBots : PerRun<Instant>()

/** Streamers and users that Twitch does not know, by name in lower case. Most of them have a new name. */
@Component
class MissingStreamers {
    private var lastMissing = emptySet<String>()

    @Volatile private var missing = emptySet<String>()

    operator fun contains(name: String) = name.lowercase() in missing

    /** Only what is missing twice in a row counts, because an answer can have gaps. */
    @Synchronized
    fun update(names: Set<String>) {
        missing = names intersect lastMissing
        lastMissing = names
    }
}
