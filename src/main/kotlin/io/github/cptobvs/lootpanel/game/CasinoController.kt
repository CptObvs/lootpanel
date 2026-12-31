package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Casino")
@RestController
@RequestMapping("/casino")
class CasinoController(
    private val casino: CasinoService,
    private val blackjack: BlackjackService,
    private val roulette: RouletteService,
    private val acidMine: AcidMineService,
) {
    /** The balance and where it came from. */
    @GetMapping
    fun getCasino(
        @AuthenticationPrincipal user: CurrentUser,
    ) = casino.overview(user.id)

    /** The table that all users share. Changes arrive as events, see `/events`. */
    @GetMapping("/roulette")
    fun getRoulette() = roulette.table()

    /** Replaces the bets of the user in this round. The wheel turns once all who have bet are ready, or in time. */
    @PutMapping("/roulette/bets")
    fun placeBets(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: RouletteRequest,
    ) = roulette.bet(user.id, request)

    /** The table that all users share, as with roulette. */
    @GetMapping("/blackjack")
    fun getBlackjack() = blackjack.table()

    /** Takes a seat for the next round. It starts at once, unless others who have just played may want to join. */
    @PostMapping("/blackjack")
    fun betBlackjack(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: BlackjackRequest,
    ) = blackjack.bet(user.id, request.bet)

    @PostMapping("/blackjack/hit")
    fun hitBlackjack(
        @AuthenticationPrincipal user: CurrentUser,
    ) = blackjack.hit(user.id)

    @PostMapping("/blackjack/stand")
    fun standBlackjack(
        @AuthenticationPrincipal user: CurrentUser,
    ) = blackjack.stand(user.id)

    @PostMapping("/blackjack/double")
    fun doubleBlackjack(
        @AuthenticationPrincipal user: CurrentUser,
    ) = blackjack.double(user.id)

    /** Free coins for those who have hardly any left. */
    @GetMapping("/acid-mine")
    fun getAcidMine(
        @AuthenticationPrincipal user: CurrentUser,
    ) = acidMine.find(user.id)

    @PostMapping("/acid-mine")
    fun enterAcidMine(
        @AuthenticationPrincipal user: CurrentUser,
    ) = acidMine.enter(user.id)

    @PostMapping("/acid-mine/turn")
    fun turnStone(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: AcidStoneRequest,
    ) = acidMine.turn(user.id, request.stone)

    @PostMapping("/acid-mine/leave")
    fun leaveAcidMine(
        @AuthenticationPrincipal user: CurrentUser,
    ) = acidMine.leave(user.id)
}
