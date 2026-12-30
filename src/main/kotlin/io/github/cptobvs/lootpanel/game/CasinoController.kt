package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Casino")
@RestController
@RequestMapping("/casino")
class CasinoController(private val casino: CasinoService) {
    /** The balance, where it came from and the round of blackjack. */
    @GetMapping
    fun getCasino(
        @AuthenticationPrincipal user: CurrentUser,
    ) = casino.overview(user.id)

    @PostMapping("/roulette")
    fun spinRoulette(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: RouletteRequest,
    ) = casino.spin(user.id, request.bets)

    @PostMapping("/blackjack")
    fun dealBlackjack(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: BlackjackRequest,
    ) = casino.deal(user.id, request.bet)

    @PostMapping("/blackjack/hit")
    fun hitBlackjack(
        @AuthenticationPrincipal user: CurrentUser,
    ) = casino.hit(user.id)

    @PostMapping("/blackjack/stand")
    fun standBlackjack(
        @AuthenticationPrincipal user: CurrentUser,
    ) = casino.stand(user.id)

    @PostMapping("/blackjack/double")
    fun doubleBlackjack(
        @AuthenticationPrincipal user: CurrentUser,
    ) = casino.double(user.id)
}
