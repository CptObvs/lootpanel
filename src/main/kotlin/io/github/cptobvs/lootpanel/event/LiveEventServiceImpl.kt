package io.github.cptobvs.lootpanel.event

import io.github.cptobvs.lootpanel.chat.ChatMessageDeleted
import io.github.cptobvs.lootpanel.chat.ChatMessageSent
import io.github.cptobvs.lootpanel.common.EventStream
import io.github.cptobvs.lootpanel.common.ServerSentEvent
import io.github.cptobvs.lootpanel.game.BlackjackChanged
import io.github.cptobvs.lootpanel.game.RouletteChanged
import io.github.cptobvs.lootpanel.game.RouletteReaction
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceDeleted
import io.github.cptobvs.lootpanel.instance.InstanceMapper
import io.github.cptobvs.lootpanel.user.AccessChanged
import io.github.cptobvs.lootpanel.user.CurrentUser
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service
import org.springframework.transaction.event.TransactionalEventListener
import tools.jackson.databind.json.JsonMapper
import java.util.concurrent.ConcurrentHashMap

@Service
class LiveEventServiceImpl(private val mapper: InstanceMapper, private val json: JsonMapper) : LiveEventService {
    private val subscribers = ConcurrentHashMap<EventStream, CurrentUser>()

    override fun subscribe(user: CurrentUser): EventStream {
        lateinit var stream: EventStream
        stream = EventStream(onClose = { subscribers -= stream })
        subscribers[stream] = user
        return stream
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

    /** Browsers connect again if they are still allowed to. */
    @TransactionalEventListener(fallbackExecution = true)
    fun onAccessChanged(event: AccessChanged) {
        subscribers.filterValues { it.id == event.userId }.keys.forEach {
            subscribers -= it
            it.close()
        }
    }

    private fun publish(type: EventType, data: Any, isFor: (CurrentUser) -> Boolean = { true }) {
        val event = ServerSentEvent(json.writeValueAsString(data), type.value)
        subscribers.forEach { (stream, user) ->
            if (isFor(user)) stream.offer(event)
        }
    }

    private enum class EventType(val value: String) {
        INSTANCE("instance"),
        INSTANCE_DELETED("instance_deleted"),
        CHAT_MESSAGE("chat_message"),
        CHAT_MESSAGE_DELETED("chat_message_deleted"),
        ROULETTE("roulette"),
        ROULETTE_REACTION("roulette_reaction"),
        BLACKJACK("blackjack"),
    }
}
