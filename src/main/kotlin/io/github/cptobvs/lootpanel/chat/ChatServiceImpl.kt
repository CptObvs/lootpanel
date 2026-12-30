package io.github.cptobvs.lootpanel.chat

import io.github.cptobvs.lootpanel.common.ForbiddenException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.github.cptobvs.lootpanel.user.Permission
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.util.UUID
import java.util.concurrent.TimeUnit

@Service
class ChatServiceImpl(
    private val messages: ChatRepository,
    private val users: UserRepository,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : ChatService {
    private val sent = SlidingWindow(WINDOW, MAX_IN_WINDOW, clock)

    override fun latest() = messages.findLatest(SHOWN)

    @Transactional
    override fun send(userId: String, message: String, loud: Boolean): ChatMessage {
        if (sent.add(userId) > MAX_IN_WINDOW) throw TooManyRequestsException("Too many messages. Wait a moment.")
        val author = users.findById(userId).orElseThrow()
        val added = ChatMessage(
            id = UUID.randomUUID().toString(),
            userId = userId,
            username = author.username,
            flair = author.flair,
            nameColor = author.nameColor,
            badge = author.badgeAt(clock.instant()),
            message = message.trim(),
            loud = loud,
            sentAt = clock.instant(),
        )
        messages.add(added)
        events.publishEvent(ChatMessageSent(added))
        return added
    }

    @Transactional
    override fun delete(id: String, requestedBy: CurrentUser) {
        val author = messages.findAuthorId(id) ?: throw NotFoundException("Message not found")
        if (author != requestedBy.id && !requestedBy.can(Permission.MANAGE_USERS)) {
            throw ForbiddenException("This is not your message")
        }
        messages.delete(id)
        events.publishEvent(ChatMessageDeleted(id))
    }

    @Scheduled(initialDelay = 0, fixedDelay = 24, timeUnit = TimeUnit.HOURS)
    override fun deleteOld() = messages.deleteBefore(clock.instant() - KEEP)

    private companion object {
        const val SHOWN = 100
        const val MAX_IN_WINDOW = 10
        val WINDOW: Duration = Duration.ofSeconds(30)
        val KEEP: Duration = Duration.ofDays(30)
    }
}
