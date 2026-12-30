package io.github.cptobvs.lootpanel.notification

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Pattern
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/** Other addresses are refused: the server must not send requests to wherever a user wants. */
private const val WEBHOOK_URL = "https://(?:(?:ptb|canary)\\.)?discord(?:app)?\\.com/api/webhooks/\\d+/[\\w-]+"

data class DiscordWebhookRequest(
    @field:Pattern(regexp = WEBHOOK_URL, message = "must look like https://discord.com/api/webhooks/…")
    val url: String,
)

data class NotificationChoice(val muted: Set<NotificationKind>)

@Tag(name = "Account")
@RestController
@RequestMapping("/account")
class NotificationController(private val notifications: NotificationService) {
    /** What the user does not want to be notified about, on Discord and in browsers. */
    @GetMapping("/notifications")
    fun getNotifications(
        @AuthenticationPrincipal user: CurrentUser,
    ) = NotificationChoice(notifications.muted(user.id))

    @PutMapping("/notifications")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun chooseNotifications(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: NotificationChoice,
    ) = notifications.mute(user.id, request.muted)

    @PutMapping("/discord-webhook")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun setDiscordWebhook(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: DiscordWebhookRequest,
    ) =
        notifications.setWebhook(user.id, request.url)

    @DeleteMapping("/discord-webhook")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removeDiscordWebhook(
        @AuthenticationPrincipal user: CurrentUser,
    ) = notifications.setWebhook(user.id, null)

    @PostMapping("/discord-webhook/test")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun testDiscordWebhook(
        @AuthenticationPrincipal user: CurrentUser,
    ) = notifications.sendTest(user.id)
}
