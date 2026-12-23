package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Results")
@RestController
@RequestMapping("/instances/{id}")
class ResultsController(private val results: ResultsService) {
    /** Channel points per streamer of a points miner, and how they have changed. */
    @GetMapping("/points")
    fun getPoints(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = results.points(id, user)

    /** Drops that a drops miner has claimed, the newest first. */
    @GetMapping("/drops")
    fun getDrops(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = results.drops(id, user)

    /** Games that a free games bot has found, and the accounts it uses. */
    @GetMapping("/games")
    fun getGames(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = results.freeGames(id, user)

    /** Ticks off a code that the user has redeemed, or takes that back. */
    @PutMapping("/redeemed-codes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun markCode(
        @PathVariable id: String,
        @RequestBody request: RedeemedCodeRequest,
        @AuthenticationPrincipal user: CurrentUser,
    ) = results.markCode(id, request, user)
}
