package io.github.cptobvs.lootpanel.steam

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Steam")
@RestController
@RequestMapping("/instances/{id}/steam")
class SteamController(private val steam: SteamService) {
    /** Get a QR code for the Steam app. Steam replaces it after some seconds, which follows as an event. */
    @PostMapping("/login")
    fun startSteamLogin(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = steam.startLogin(id, user)

    /** Let the owner play in peace. The bot stays logged in and waits until it is resumed or started again. */
    @PostMapping("/pause")
    fun pauseSteam(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = steam.pause(id, user)

    @PostMapping("/resume")
    fun resumeSteam(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = steam.resume(id, user)

    /** Games with trading cards that the bot has found so far, including skipped and finished ones. */
    @GetMapping("/games")
    fun getSteamGames(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = steam.games(id, user)
}
