package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Games")
@RestController
@RequestMapping("/games")
class GameController(private val duels: DuelService, private val lock: LockService) {
    /** One's own duels, the latest first. Changes arrive as events, see `/events`. */
    @GetMapping
    fun getGames(
        @AuthenticationPrincipal user: CurrentUser,
    ) = duels.overview(user.id)

    @PostMapping("/duels")
    @ResponseStatus(HttpStatus.CREATED)
    fun challenge(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: DuelRequest,
    ) = duels.challenge(user.id, request)

    @PostMapping("/duels/{id}/dig")
    fun dig(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: DigRequest,
    ) = duels.dig(id, user.id, request.cell)

    @PostMapping("/duels/{id}/bots")
    fun sendBots(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: HeistRequest,
    ) = duels.sendBots(id, user.id, request.bots)

    @PostMapping("/duels/{id}/give-up")
    fun giveUp(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = duels.giveUp(id, user.id)

    /** The lock of the day, the same for everyone. */
    @GetMapping("/lock")
    fun getLock(
        @AuthenticationPrincipal user: CurrentUser,
    ) = lock.today(user.id)

    @PostMapping("/lock")
    fun guessLock(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: GuessRequest,
    ) = lock.guess(user.id, request)
}
