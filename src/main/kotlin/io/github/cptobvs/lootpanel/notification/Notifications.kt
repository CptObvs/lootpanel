package io.github.cptobvs.lootpanel.notification

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.user.Permission

/** What users can turn off separately. */
enum class NotificationKind(
    @get:JsonValue override val value: String,
) : NamedValue {
    GAMES("games"),
    DROPS("drops"),
    CODES("codes"),
    LOGINS("logins"),

    /** A streamer has enough points for what the user saves for. */
    POINTS("points"),

    /** A bot has stopped. */
    BOTS("bots"),

    /** Someone has bought what the user offered. */
    SHOP("shop"),

    /** Only for those who take care of the panel. */
    ADMIN("admin"),
}

/** Something that a user should learn about while the browser is closed. */
sealed interface Notification {
    /** Null for messages that always arrive. */
    val kind: NotificationKind?
    val text: String

    /** For browsers, which know the language of their user. */
    val german: String
}

/** @property withCode the titles that the user still has to redeem */
data class GamesClaimed(val titles: List<String>, val withCode: List<String> = emptyList()) : Notification {
    override val kind get() = NotificationKind.GAMES
    override val text get() = "🎁 Claimed: ${titles.joinToString()}" + codes("Redeem the code yourself")
    override val german get() = "🎁 Abgeholt: ${titles.joinToString()}" + codes("Noch einlösen")

    private fun codes(hint: String) = if (withCode.isEmpty()) "" else ". 🎟️ $hint: ${withCode.joinToString()}"
}

/** Reminds of codes that nobody has ticked off. */
data class CodesWaiting(val titles: List<String>) : Notification {
    override val kind get() = NotificationKind.CODES
    override val text get() = "🎟️ Not redeemed yet: ${list("more")}. LootPanel has the codes."
    override val german get() = "🎟️ Noch nicht eingelöst: ${list("weitere")}. Die Codes stehen in LootPanel."

    /** The first reminder can be about years of codes. */
    private fun list(more: String) =
        titles.joinToString(limit = MAX_TITLES, truncated = "${titles.size - MAX_TITLES} $more")

    private companion object {
        const val MAX_TITLES = 5
    }
}

data class DropsClaimed(val rewards: List<String>) : Notification {
    override val kind get() = NotificationKind.DROPS
    override val text get() = "🪂 New drops: ${rewards.joinToString()}"
    override val german get() = "🪂 Neue Drops: ${rewards.joinToString()}"
}

/** A drops miner should watch them, but Twitch hands out nothing before the user has linked an account. */
data class GamesNotLinked(val games: List<String>) : Notification {
    override val kind get() = NotificationKind.DROPS
    override val text get() = "🔗 No drops yet for ${games.joinToString()}. Link your game account on Twitch first."
    override val german
        get() = "🔗 Noch keine Drops für ${games.joinToString()}. Verknüpfe erst deinen Spiel-Account bei Twitch."
}

data class BotCrashed(val bot: String, val reason: String) : Notification {
    override val kind get() = NotificationKind.BOTS
    override val text get() = "⚠️ $bot is no longer running. $reason"
    override val german get() = "⚠️ $bot läuft nicht mehr. LootPanel zeigt, warum."
}

/** A points miner is running and somebody is live, but the points stand still. */
data class BotEarnsNothing(val bot: String) : Notification {
    override val kind get() = NotificationKind.BOTS
    override val text get() = "🪫 $bot is running but has not earned any points for hours. LootPanel shows what helps."
    override val german get() = "🪫 $bot läuft, bekommt aber seit Stunden keine Kanalpunkte. LootPanel weiß Rat."
}

/** @property reward null if the user only wanted that many points */
data class PointsGoalReached(val streamer: String, val reward: String?, val cost: Long) : Notification {
    override val kind get() = NotificationKind.POINTS
    override val text get() = "🎯 You have enough points for ${reward ?: "your goal"} on $streamer ($cost)."
    override val german get() = "🎯 Deine Punkte bei $streamer reichen für ${reward ?: "dein Sparziel"} ($cost)."
}

data class BotExpired(val bot: String) : Notification {
    override val kind get() = NotificationKind.BOTS
    override val text get() = "⏱️ $bot has stopped because its runtime is over. Start it again to continue."
    override val german get() = "⏱️ $bot wurde gestoppt, weil seine Laufzeit vorbei ist. Starte ihn neu."
}

data class TwitchLoginNeeded(val bot: String, val code: String, val url: String) : Notification {
    override val kind get() = NotificationKind.LOGINS
    override val text get() = "🔑 $bot needs a Twitch login: enter the code $code on $url"
    override val german get() = "🔑 $bot braucht einen Twitch-Login. Der Code ist $code."
}

data class KickLoginNeeded(val bot: String) : Notification {
    override val kind get() = NotificationKind.LOGINS
    override val text get() = "🔑 $bot needs a Kick login. LootPanel shows how."
    override val german get() = "🔑 $bot braucht einen Kick-Login. LootPanel zeigt, wie."
}

data class SteamLoginNeeded(val bot: String) : Notification {
    override val kind get() = NotificationKind.LOGINS
    override val text get() = "🔑 $bot needs a Steam login. LootPanel shows how."
    override val german get() = "🔑 $bot braucht einen Steam-Login. LootPanel zeigt, wie."
}

data class StoreNeedsUser(val bot: String, val store: String) : Notification {
    override val kind get() = NotificationKind.LOGINS
    override val text get() = "🔑 $bot needs you at $store. LootPanel shows what to do."
    override val german get() = "🔑 $bot braucht dich bei $store. LootPanel zeigt, was zu tun ist."
}

data class UpdatesFound(val names: List<String>) : Notification {
    override val kind get() = NotificationKind.ADMIN
    override val text get() = "⬆️ Updates for ${names.joinToString()}. The overview in the admin area has the details."
    override val german get() = "⬆️ Updates für ${names.joinToString()}. Details stehen im Admin-Bereich."
}

data class ServerProblems(val names: List<String>) : Notification {
    override val kind get() = NotificationKind.ADMIN
    override val text get() = "🚨 The server has problems: ${names.joinToString()}. The admin area shows more."
    override val german get() = "🚨 Der Server hat Probleme: ${names.joinToString()}. Mehr steht im Admin-Bereich."
}

data class AccessRequested(val username: String) : Notification {
    override val kind get() = NotificationKind.ADMIN
    override val text get() = "🙋 $username would like to have an account. The admin area shows the request."
    override val german get() = "🙋 $username möchte einen Zugang. Die Anfrage steht im Admin-Bereich."
}

data class PasswordRequested(val username: String) : Notification {
    override val kind get() = NotificationKind.ADMIN
    override val text get() = "🔑 $username has forgotten the password. The admin area shows the request."
    override val german get() = "🔑 $username hat das Passwort vergessen. Die Anfrage steht im Admin-Bereich."
}

data class RewardSold(val title: String, val price: Long) : Notification {
    override val kind get() = NotificationKind.SHOP
    override val text get() = if (price > 0) "🪙 Sold: $title. You get $price coins." else "🎟️ Someone took: $title"
    override val german
        get() = if (price >
            0
        ) {
            "🪙 Verkauft: $title. Du bekommst $price Coins."
        } else {
            "🎟️ Jemand hat sich geholt: $title"
        }
}

data class OfferMade(val username: String, val title: String) : Notification {
    override val kind get() = NotificationKind.ADMIN
    override val text get() = "🪙 $username offers $title for the shop. The admin area shows the offer."
    override val german get() = "🪙 $username bietet $title für den Shop an. Das Angebot steht im Admin-Bereich."
}

data class StoreLoginNeeded(val store: String) : Notification {
    override val kind get() = NotificationKind.LOGINS
    override val text get() = "🔑 $store: please log in again."
    override val german get() = "🔑 $store: Bitte logge dich neu ein."
}

data class ClaimItYourself(val title: String, val store: String) : Notification {
    override val kind get() = NotificationKind.GAMES
    override val text get() = "🎮 $title is free at $store, but you have to claim it yourself."
    override val german get() = "🎮 $title ist gratis bei $store, aber du musst es selbst abholen."
}

data object TestNotification : Notification {
    override val kind = null
    override val text = "✅ LootPanel notifications work."
    override val german = "✅ Die Benachrichtigungen funktionieren."
}

/** Application event that asks for a notification about a bot, or without one about the community. */
data class UserNotification(val userId: String, val notification: Notification, val instanceId: String?)

/** Like [UserNotification], but for everyone with a permission. */
data class StaffNotification(val permission: Permission, val notification: Notification)
