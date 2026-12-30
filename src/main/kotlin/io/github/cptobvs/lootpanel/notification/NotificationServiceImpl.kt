package io.github.cptobvs.lootpanel.notification

import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRepository
import io.github.cptobvs.lootpanel.user.UserRole
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.data.repository.findByIdOrNull
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class NotificationServiceImpl(
    private val users: UserRepository,
    private val discord: DiscordClient,
    private val push: PushService,
) : NotificationService {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional
    override fun setWebhook(userId: String, url: String?) {
        users.findLockedById(userId)!!.discordWebhook = url
    }

    override fun muted(userId: String) = users.findByIdOrNull(userId)!!.mutedNotifications.toSet()

    @Transactional
    override fun mute(userId: String, kinds: Set<NotificationKind>) {
        users.findLockedById(userId)!!.mutedNotifications = kinds.toList()
    }

    override fun reaches(userId: String, kind: NotificationKind): Boolean {
        val user = users.findByIdOrNull(userId) ?: return false
        return !user.blocked && user.wants(kind) && (user.discordWebhook != null || push.isOn(userId))
    }

    override fun sendTest(userId: String) {
        val webhook =
            users.findByIdOrNull(userId)?.discordWebhook ?: throw ConflictException("No Discord webhook is set")
        if (!discord.send(webhook, TestNotification.text)) {
            throw BadGatewayException("Discord did not accept the message. Is the webhook URL still valid?")
        }
    }

    @Async
    @EventListener
    fun onNotification(event: UserNotification) {
        users.findByIdOrNull(event.userId)?.takeUnless(User::blocked)
            ?.let {
                notify(
                    it,
                    event.notification,
                    event.instanceId?.let { id -> "/instances/$id" } ?: page(event.notification),
                )
            }
    }

    @Async
    @EventListener
    fun onNotification(event: StaffNotification) =
        users.findByRoleInAndBlockedFalse(UserRole.having(event.permission)).forEach {
            notify(it, event.notification, "/admin")
        }

    /** Where to go for news that are not about a bot. */
    private fun page(news: Notification) = when (news) {
        is RewardSold -> "/community/shop"
        else -> "/bots"
    }

    private fun notify(user: User, notification: Notification, path: String) {
        if (notification.kind?.let(user::wants) == false) return
        push.send(user.id, notification, path)
        val webhook = user.discordWebhook ?: return
        if (!discord.send(webhook, notification.text)) logger.warn("Could not notify user {} on Discord", user.id)
    }
}
