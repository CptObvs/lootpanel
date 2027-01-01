package io.github.cptobvs.lootpanel.event

import io.github.cptobvs.lootpanel.chat.ChatMessageDeleted
import io.github.cptobvs.lootpanel.chat.ChatMessageSent
import io.github.cptobvs.lootpanel.common.EventStream
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.ServerSentEvent
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.game.BlackjackChanged
import io.github.cptobvs.lootpanel.game.Reaction
import io.github.cptobvs.lootpanel.game.RouletteChanged
import io.github.cptobvs.lootpanel.game.RouletteReaction
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceDeleted
import io.github.cptobvs.lootpanel.instance.InstanceMapper
import io.github.cptobvs.lootpanel.mine.ShaftDug
import io.github.cptobvs.lootpanel.user.AccessChanged
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.event.TransactionalEventListener
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Service
class LiveEventServiceImpl(
    private val mapper: InstanceMapper,
    private val json: JsonMapper,
    private val users: UserRepository,
    clock: Clock,
) : LiveEventService {
    private val subscribers = ConcurrentHashMap<EventStream, CurrentUser>()
    private val cheers = SlidingWindow(CHEER_WINDOW, MAX_CHEERS, clock)

    /** Without those who hide from the others. */
    @Volatile private var online = emptyList<OnlineUser>()

    override fun subscribe(user: CurrentUser): EventStream {
        lateinit var stream: EventStream
        stream = EventStream(onClose = { subscribers -= stream })
        subscribers[stream] = user
        stream.offer(toEvent(EventType.ONLINE, online))
        return stream
    }

    /** With a delay, so that nobody vanishes just because a browser connects again. */
    @Scheduled(fixedDelay = 3, timeUnit = TimeUnit.SECONDS)
    override fun publishOnline() {
        val ids = subscribers.values.mapTo(mutableSetOf()) { it.id }
        val now = if (ids.isEmpty()) emptyList() else findVisible(ids)
        if (now == online) return
        online = now
        publish(EventType.ONLINE, now)
    }

    private fun findVisible(ids: Set<String>) = users.findAllById(ids).filter { it.onLeaderboard && !it.blocked }
        .map(User::toOnlineUser).sortedBy { it.username.lowercase() }

    override fun cheer(userId: String, toUserId: String, reaction: Reaction) {
        if (cheers.add(userId) > MAX_CHEERS) throw TooManyRequestsException("Too many reactions. Wait a moment.")
        if (online.none { it.userId == toUserId }) throw NotFoundException("This user is not online any more")
        val cheer = Cheer(userId, users.findById(userId).orElseThrow().username, reaction)
        publish(EventType.CHEER, cheer) { it.id == toUserId }
    }

    @TransactionalEventListener
    fun onChanged(event: InstanceChanged) =
        publish(EventType.INSTANCE, mapper.toResponse(event.instance)) { it.canAccessBotsOf(event.instance.userId) }

    @TransactionalEventListener
    fun onDeleted(event: InstanceDeleted) =
        publish(EventType.INSTANCE_DELETED, mapOf("id" to event.instanceId)) { it.canAccessBotsOf(event.userId) }

    @TransactionalEventListener
    fun onSent(event: ChatMessageSent) = publish(EventType.CHAT_MESSAGE, event.message)

    @TransactionalEventListener
    fun onDeleted(event: ChatMessageDeleted) = publish(EventType.CHAT_MESSAGE_DELETED, event)

    @TransactionalEventListener
    fun onRoulette(event: RouletteChanged) = publish(EventType.ROULETTE, event.table)

    /** Nothing is saved, so there is no transaction. */
    @EventListener
    fun onReaction(event: RouletteReaction) = publish(EventType.ROULETTE_REACTION, event)

    @TransactionalEventListener
    fun onBlackjack(event: BlackjackChanged) = publish(EventType.BLACKJACK, event.table)

    @TransactionalEventListener
    fun onDug(event: ShaftDug) = publish(EventType.SHAFT, event)

    /** Browsers connect again if they are still allowed to. */
    @TransactionalEventListener(fallbackExecution = true)
    fun onAccessChanged(event: AccessChanged) {
        subscribers.filterValues { it.id == event.userId }.keys.forEach {
            subscribers -= it
            it.close()
        }
    }

    private fun publish(type: EventType, data: Any, isFor: (CurrentUser) -> Boolean = { true }) {
        val event = toEvent(type, data)
        subscribers.forEach { (stream, user) ->
            if (isFor(user)) stream.offer(event)
        }
    }

    private fun toEvent(type: EventType, data: Any) = ServerSentEvent(json.writeValueAsString(data), type.value)

    private companion object {
        const val MAX_CHEERS = 6
        val CHEER_WINDOW: Duration = Duration.ofSeconds(30)
    }

    private enum class EventType(val value: String) {
        INSTANCE("instance"),
        INSTANCE_DELETED("instance_deleted"),
        CHAT_MESSAGE("chat_message"),
        CHAT_MESSAGE_DELETED("chat_message_deleted"),
        ROULETTE("roulette"),
        ROULETTE_REACTION("roulette_reaction"),
        BLACKJACK("blackjack"),
        ONLINE("online"),
        CHEER("cheer"),
        SHAFT("shaft"),
    }
}
