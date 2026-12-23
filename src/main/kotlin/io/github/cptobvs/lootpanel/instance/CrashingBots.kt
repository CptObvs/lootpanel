package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap

/** Bots that crash again and again but still get the chance to recover. The monitor finds them anew after a restart. */
@Component
class CrashingBots {
    private val ids = ConcurrentHashMap.newKeySet<String>()

    operator fun contains(instanceId: String) = instanceId in ids

    /** Returns whether this is new. */
    fun update(instanceId: String, isCrashing: Boolean): Boolean =
        if (isCrashing) ids.add(instanceId) else ids.remove(instanceId)
}
