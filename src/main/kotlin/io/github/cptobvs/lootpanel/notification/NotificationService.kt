package io.github.cptobvs.lootpanel.notification

interface NotificationService {
    /** Set the Discord webhook. Null turns notifications off. */
    fun setWebhook(userId: String, url: String?)

    /** Send a test message and fail if Discord does not accept it. */
    fun sendTest(userId: String)
}
