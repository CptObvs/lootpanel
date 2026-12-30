package io.github.cptobvs.lootpanel.notification

import io.github.cptobvs.lootpanel.user.Permission

/** Something that a user should learn about while the browser is closed. */
sealed interface Notification {
    val text: String

    /** For browsers, which know the language of their user. */
    val german: String
}

data class GamesClaimed(val titles: List<String>) : Notification {
    override val text get() = "🎁 Claimed: ${titles.joinToString()}"
    override val german get() = "🎁 Abgeholt: ${titles.joinToString()}"
}

data class DropsClaimed(val rewards: List<String>) : Notification {
    override val text get() = "🪂 New drops: ${rewards.joinToString()}"
    override val german get() = "🪂 Neue Drops: ${rewards.joinToString()}"
}

data class BotCrashed(val bot: String, val reason: String) : Notification {
    override val text get() = "⚠️ $bot is no longer running. $reason"
    override val german get() = "⚠️ $bot läuft nicht mehr. LootPanel zeigt, warum."
}

data class BotExpired(val bot: String) : Notification {
    override val text get() = "⏱️ $bot has stopped because its runtime is over. Start it again to continue."
    override val german get() = "⏱️ $bot wurde gestoppt, weil seine Laufzeit vorbei ist. Starte ihn neu."
}

data class TwitchLoginNeeded(val bot: String, val code: String, val url: String) : Notification {
    override val text get() = "🔑 $bot needs a Twitch login: enter the code $code on $url"
    override val german get() = "🔑 $bot braucht einen Twitch-Login. Der Code ist $code."
}

data class KickLoginNeeded(val bot: String) : Notification {
    override val text get() = "🔑 $bot needs a Kick login. LootPanel shows how."
    override val german get() = "🔑 $bot braucht einen Kick-Login. LootPanel zeigt, wie."
}

data class SteamLoginNeeded(val bot: String) : Notification {
    override val text get() = "🔑 $bot needs a Steam login. LootPanel shows how."
    override val german get() = "🔑 $bot braucht einen Steam-Login. LootPanel zeigt, wie."
}

data class StoreNeedsUser(val bot: String, val store: String) : Notification {
    override val text get() = "🔑 $bot needs you at $store. LootPanel shows what to do."
    override val german get() = "🔑 $bot braucht dich bei $store. LootPanel zeigt, was zu tun ist."
}

data class UpdatesFound(val names: List<String>) : Notification {
    override val text get() = "⬆️ Updates for ${names.joinToString()}. The overview in the admin area has the details."
    override val german get() = "⬆️ Updates für ${names.joinToString()}. Details stehen im Admin-Bereich."
}

data class ServerProblems(val names: List<String>) : Notification {
    override val text get() = "🚨 The server has problems: ${names.joinToString()}. The admin area shows more."
    override val german get() = "🚨 Der Server hat Probleme: ${names.joinToString()}. Mehr steht im Admin-Bereich."
}

data class AccessRequested(val username: String) : Notification {
    override val text get() = "🙋 $username would like to have an account. The admin area shows the request."
    override val german get() = "🙋 $username möchte einen Zugang. Die Anfrage steht im Admin-Bereich."
}

data class PasswordRequested(val username: String) : Notification {
    override val text get() = "🔑 $username has forgotten the password. The admin area shows the request."
    override val german get() = "🔑 $username hat das Passwort vergessen. Die Anfrage steht im Admin-Bereich."
}

data object TestNotification : Notification {
    override val text = "✅ LootPanel notifications work."
    override val german = "✅ Die Benachrichtigungen funktionieren."
}

/** Application event that asks for a notification. */
data class UserNotification(val userId: String, val notification: Notification)

/** Like [UserNotification], but for everyone with a permission. */
data class StaffNotification(val permission: Permission, val notification: Notification)
