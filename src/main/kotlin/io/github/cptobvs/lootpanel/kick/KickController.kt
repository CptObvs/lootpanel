package io.github.cptobvs.lootpanel.kick

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Letters, digits and what else is allowed in a cookie that is encoded for URLs. */
private const val TOKEN = "([A-Za-z0-9._~|+/=-]|%[0-9A-Fa-f]{2})+"

class KickTokenRequest(
    @field:Size(min = 20, max = 2000, message = TOKEN_MESSAGE)
    @field:Pattern(regexp = TOKEN, message = TOKEN_MESSAGE)
    val token: String,
)

private const val TOKEN_MESSAGE = "is not a session token of Kick"

@Tag(name = "Kick")
@RestController
@RequestMapping("/instances/{id}/kick")
class KickController(private val kick: KickService) {
    /**
     * Get a link and a code for logging in to Kick. They are valid for some minutes.
     * A bot with a token first forgets it and restarts.
     */
    @PostMapping("/login")
    fun startKickLogin(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = kick.startLogin(id, user)

    /** Log in with the value of the cookie `session_token` of kick.com. The bot restarts with it. */
    @PutMapping("/token")
    fun setKickToken(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: KickTokenRequest,
    ) = kick.setToken(id, user, request.token)

    /** Games that have drops on Kick, as far as the bot has found out. */
    @GetMapping("/games")
    fun getKickGames(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = kick.games(id, user)
}
