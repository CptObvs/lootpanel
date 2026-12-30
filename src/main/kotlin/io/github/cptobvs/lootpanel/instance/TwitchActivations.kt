package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component

/** The code that a user has to enter on Twitch to log a points miner in. */
data class TwitchActivation(val code: String) {
    val url: String get() = "https://www.twitch.tv/activate?device-code=$code"
}

/** Pending activations by instance. They are read from the output, so there is no need to store them. */
@Component
class TwitchActivations : PerRun<TwitchActivation>() {
    companion object {
        private val CODE = Regex("enter this code: ([A-Z0-9]{6,})")

        /** The miner prints this right after the login. */
        private const val LOGGED_IN = "Saving cookies"

        fun find(lines: List<String>): TwitchActivation? =
            lines.asReversed().takeWhile { LOGGED_IN !in it }.firstNotNullOfOrNull { CODE.find(it) }
                ?.let { TwitchActivation(it.groupValues[1]) }
    }
}
