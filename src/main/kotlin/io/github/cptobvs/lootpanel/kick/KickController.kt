package io.github.cptobvs.lootpanel.kick

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Kick")
@RestController
@RequestMapping("/instances/{id}/kick")
class KickController(private val kick: KickService) {
    /** Get a link and a code for logging in to Kick. They are valid for some minutes. */
    @PostMapping("/login")
    fun startKickLogin(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = kick.startLogin(id, user)

    /** Games that have drops on Kick, as far as the bot has found out. */
    @GetMapping("/games")
    fun getKickGames(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = kick.games(id, user)
}
