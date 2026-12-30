package io.github.cptobvs.lootpanel.event

import io.github.cptobvs.lootpanel.common.EventStreamResponse
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Bots")
@RestController
class LiveEventController(private val events: LiveEventService) {
    /**
     * Server-Sent Events `instance`, `instance_deleted`, `chat_message`, `chat_message_deleted` and `roulette`
     * after each change.
     */
    @EventStreamResponse
    @GetMapping("/events")
    fun streamEvents(
        @AuthenticationPrincipal user: CurrentUser,
        response: HttpServletResponse,
    ) =
        events.subscribe(user).writeTo(response)
}
