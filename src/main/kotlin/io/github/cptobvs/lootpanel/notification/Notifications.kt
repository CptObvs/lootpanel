package io.github.cptobvs.lootpanel.notification

/** Something that a user should learn about while the browser is closed. */
sealed interface Notification {
    val text: String
}

data class GamesClaimed(val titles: List<String>) : Notification {
    override val text get() = "🎁 Claimed: ${titles.joinToString()}"
}

data class BotCrashed(val bot: String, val reason: String) : Notification {
    override val text get() = "⚠️ $bot is no longer running. $reason"
}

data class BotExpired(val bot: String) : Notification {
    override val text get() = "⏱️ $bot has stopped because its runtime is over. Start it again to continue."
}

data class TwitchLoginNeeded(val bot: String, val code: String, val url: String) : Notification {
    override val text get() = "🔑 $bot needs a Twitch login: enter the code $code on $url"
}

data class KickLoginNeeded(val bot: String) : Notification {
    override val text get() = "🔑 $bot needs a Kick login. LootPanel shows how."
}

data class UpdatesFound(val names: List<String>) : Notification {
    override val text get() = "⬆️ Updates for ${names.joinToString()}. The overview in the admin area has the details."
}

data class ServerProblems(val names: List<String>) : Notification {
    override val text get() = "🚨 The server has problems: ${names.joinToString()}. The admin area shows more."
}

data object TestNotification : Notification {
    override val text = "✅ LootPanel notifications work."
}

/** Application event that asks for a notification. */
data class UserNotification(val userId: String, val notification: Notification)
