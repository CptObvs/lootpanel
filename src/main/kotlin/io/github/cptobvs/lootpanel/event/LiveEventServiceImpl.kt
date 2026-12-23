package io.github.cptobvs.lootpanel.event

import io.github.cptobvs.lootpanel.common.EventStream
import io.github.cptobvs.lootpanel.common.ServerSentEvent
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceDeleted
import io.github.cptobvs.lootpanel.instance.InstanceMapper
import io.github.cptobvs.lootpanel.user.CurrentUser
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
        publish(event.instance.userId, EventType.INSTANCE, mapper.toResponse(event.instance))

    @TransactionalEventListener
    fun onDeleted(event: InstanceDeleted) =
        publish(event.userId, EventType.INSTANCE_DELETED, mapOf("id" to event.instanceId))

    private fun publish(ownerId: String, type: EventType, data: Any) {
        val event = ServerSentEvent(json.writeValueAsString(data), type.value)
        subscribers.forEach { (stream, user) -> if (user.canAccessBotsOf(ownerId)) stream.offer(event) }
    }

    private enum class EventType(val value: String) {
        INSTANCE("instance"),
        INSTANCE_DELETED("instance_deleted"),
    }
}
