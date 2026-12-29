package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Community")
@RestController
@RequestMapping("/leaderboard")
class LeaderboardController(private val leaderboard: LeaderboardService) {
    /** What the bots of all users have collected. Everyone sees the names, but not the bots or accounts. */
    @GetMapping
    fun getLeaderboard() = leaderboard.entries()

    @GetMapping("/chest")
    fun getChest(
        @AuthenticationPrincipal user: CurrentUser,
    ) = leaderboard.chest(user.id)

    /** Once a day, there is experience in it. */
    @PostMapping("/chest")
    fun openChest(
        @AuthenticationPrincipal user: CurrentUser,
    ) = leaderboard.openChest(user.id)
}
