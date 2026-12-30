package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Games")
@RestController
@RequestMapping("/games")
class GameController(private val lock: LockService) {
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
