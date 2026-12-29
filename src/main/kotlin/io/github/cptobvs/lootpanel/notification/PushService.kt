package io.github.cptobvs.lootpanel.notification

/** Notifications in the browsers of the users, even while LootPanel is closed. */
interface PushService {
    /** Browsers only accept messages that were signed with the matching key. */
    fun publicKey(): String

    /** Show notifications in a browser from now on. It belongs to the user who came last. */
    fun subscribe(userId: String, request: PushSubscriptionRequest)

    fun unsubscribe(userId: String, endpoint: String)

    /** Returns the number of browsers that were reached. */
    fun send(userId: String, notification: Notification): Int

    /** Send a test message and fail if no browser is reached. */
    fun sendTest(userId: String)
}
