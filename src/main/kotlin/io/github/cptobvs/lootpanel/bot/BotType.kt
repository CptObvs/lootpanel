package io.github.cptobvs.lootpanel.bot

/** Names of the types in the API and the database. */
object BotType {
    const val TWITCH_DROPS = "TwitchDropsMiner"
    const val KICK_DROPS = "KickDropsMiner"
    const val TWITCH_POINTS = "TwitchPointsMiner"
    const val GAMES = "GamesClaimer"
    const val STEAM = "SteamCardFarmer"

    /** Their owners can choose the games. */
    val WITH_GAMES = setOf(KICK_DROPS, STEAM)
}
