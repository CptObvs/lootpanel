package io.github.cptobvs.lootpanel.notification

interface NotificationService {
    /** Set the Discord webhook. Null turns notifications off. */
    fun setWebhook(userId: String, url: String?)

    /** What the user does not want to hear about, on Discord and in browsers. */
    fun muted(userId: String): Set<NotificationKind>

    fun mute(userId: String, kinds: Set<NotificationKind>)

    /** Whether the user wants to hear about something and has set up a way for it. */
    fun reaches(userId: String, kind: NotificationKind): Boolean

    /** Send a test message and fail if Discord does not accept it. */
    fun sendTest(userId: String)
}
