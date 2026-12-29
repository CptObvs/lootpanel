package io.github.cptobvs.lootpanel.chat

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Community")
@RestController
@RequestMapping("/chat")
class ChatController(private val chat: ChatService) {
    /** The latest messages. New ones arrive as events, see `/events`. */
    @GetMapping
    fun listChatMessages() = chat.latest()

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun sendChatMessage(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: ChatMessageRequest,
    ) = chat.send(user.id, request.message)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteChatMessage(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = chat.delete(id, requestedBy = user)
}
