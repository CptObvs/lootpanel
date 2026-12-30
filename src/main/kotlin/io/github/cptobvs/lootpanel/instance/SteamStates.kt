package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component

/** What a Steam bot is doing. */
data class SteamState(
    val signedIn: Boolean,
    /** To be scanned with the Steam app, or opened on the phone. Steam replaces it after some seconds. */
    val qrUrl: String? = null,
    /** Names of the games that are running. */
    val farming: List<String> = emptyList(),
    val paused: Boolean = false,
    /** The owner is playing, so the bot waits. */
    val accountInUse: Boolean = false,
    val cardsLeft: Int = 0,
    /** Estimated by the bot. */
    val hoursLeft: Int = 0,
)

/** What the running Steam bots tell, by instance. */
@Component
class SteamStates : PerRun<SteamState>()
