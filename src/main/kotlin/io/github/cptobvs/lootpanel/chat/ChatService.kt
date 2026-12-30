package io.github.cptobvs.lootpanel.chat

import io.github.cptobvs.lootpanel.user.CurrentUser

/** One conversation for all users. */
interface ChatService {
    /** The oldest first. */
    fun latest(): List<ChatMessage>

    /** @param loud for all to notice, see the shop */
    fun send(userId: String, message: String, loud: Boolean = false): ChatMessage

    /** Users can delete their own messages, and those who manage users all of them. */
    fun delete(id: String, requestedBy: CurrentUser)

    /** Deletes messages after 30 days. */
    fun deleteOld()
}
