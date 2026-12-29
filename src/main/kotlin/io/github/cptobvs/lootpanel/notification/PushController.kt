package io.github.cptobvs.lootpanel.notification

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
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

/**
 * Where Chrome, Firefox, Edge and Safari accept messages.
 * Other addresses are refused: the server must not send requests to wherever a user wants.
 */
private const val PUSH_URL = "https://(?:fcm\\.googleapis\\.com|[\\w-]+\\.push\\.services\\.mozilla\\.com|" +
    "[\\w.-]+\\.notify\\.windows\\.com|[\\w-]+\\.push\\.apple\\.com)/[\\w.:/?=&%~+-]+"
private const val MAX_URL_LENGTH = 1000

enum class PushLanguage(
    @get:JsonValue override val value: String,
) : NamedValue {
    DE("de"),
    EN("en"),
}

data class PushKeyResponse(val publicKey: String)

/** The keys are what the browser calls p256dh and auth. */
data class PushSubscriptionRequest(
    @field:Pattern(regexp = PUSH_URL, message = "belongs to an unknown browser")
    @field:Size(max = MAX_URL_LENGTH)
    val endpoint: String,
    @field:Pattern(regexp = "[\\w-]{87}") val publicKey: String,
    @field:Pattern(regexp = "[\\w-]{22}") val auth: String,
    val language: PushLanguage,
)

data class PushEndpointRequest(val endpoint: String)

@Tag(name = "Account")
@RestController
@RequestMapping("/account/push")
class PushController(private val push: PushService) {
    @GetMapping("/key")
    fun getPushKey() = PushKeyResponse(push.publicKey())

    @PutMapping("/subscription")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun subscribeToPush(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: PushSubscriptionRequest,
    ) = push.subscribe(user.id, request)

    @DeleteMapping("/subscription")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unsubscribeFromPush(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: PushEndpointRequest,
    ) = push.unsubscribe(user.id, request.endpoint)

    @PostMapping("/test")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun testPush(
        @AuthenticationPrincipal user: CurrentUser,
    ) = push.sendTest(user.id)
}
