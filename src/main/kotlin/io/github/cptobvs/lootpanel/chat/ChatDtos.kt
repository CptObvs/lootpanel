package io.github.cptobvs.lootpanel.chat

import io.github.cptobvs.lootpanel.user.Flair
import io.github.cptobvs.lootpanel.user.NameColor
import io.github.cptobvs.lootpanel.user.UserBadge
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant

private const val MAX_LENGTH = 300

data class ChatMessage(
    val id: String,
    val userId: String,
    val username: String,
    val flair: Flair?,
    val nameColor: NameColor?,
    val badge: UserBadge?,
    val message: String,
    /** Paid for with coins, so that nobody misses it. */
    val loud: Boolean,
    val sentAt: Instant,
)

data class ChatMessageRequest(
    @field:NotBlank
    @field:Size(max = MAX_LENGTH)
    val message: String,
)

data class ChatMessageSent(val message: ChatMessage)

data class ChatMessageDeleted(val id: String)
