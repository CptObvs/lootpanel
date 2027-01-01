package io.github.cptobvs.lootpanel.event

import io.github.cptobvs.lootpanel.common.EventStreamResponse
import io.github.cptobvs.lootpanel.game.ReactionRequest
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Bots")
@RestController
class LiveEventController(private val events: LiveEventService) {
    /**
     * Server-Sent Events `instance`, `instance_deleted`, `chat_message`, `chat_message_deleted`, `roulette`,
     * `blackjack`, `online` and `shaft` after each change, `roulette_reaction` and `cheer` for what users show others.
     */
    @EventStreamResponse
    @GetMapping("/events")
    fun streamEvents(
        @AuthenticationPrincipal user: CurrentUser,
        response: HttpServletResponse,
    ) =
        events.subscribe(user).writeTo(response)

    /** Only for users who are online, as the event `online` tells. */
    @PostMapping("/online/{userId}/cheers")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cheer(
        @PathVariable userId: String,
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: ReactionRequest,
    ) = events.cheer(user.id, userId, request.reaction)
}
