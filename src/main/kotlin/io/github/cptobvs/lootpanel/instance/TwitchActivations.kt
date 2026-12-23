package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap

/** The code that a user has to enter on Twitch to log a points miner in. */
data class TwitchActivation(val code: String) {
    val url: String get() = "https://www.twitch.tv/activate?device-code=$code"
}

/** Pending activations by instance. They are read from the output, so there is no need to store them. */
@Component
class TwitchActivations {
    private val pending = ConcurrentHashMap<String, TwitchActivation>()

    operator fun get(instanceId: String): TwitchActivation? = pending[instanceId]

    /** Remember the activation, null if there is none. Returns whether it changed. */
    fun update(instanceId: String, activation: TwitchActivation?): Boolean {
        val previous = if (activation == null) pending.remove(instanceId) else pending.put(instanceId, activation)
        return previous != activation
    }

    companion object {
        private val CODE = Regex("enter this code: ([A-Z0-9]{6,})")

        fun find(lines: List<String>): TwitchActivation? =
            lines.asReversed().firstNotNullOfOrNull { CODE.find(it) }?.let { TwitchActivation(it.groupValues[1]) }
    }
}
