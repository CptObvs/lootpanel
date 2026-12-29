package io.github.cptobvs.lootpanel.leaderboard

import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Results")
@RestController
@RequestMapping("/leaderboard")
class LeaderboardController(private val leaderboard: LeaderboardService) {
    /** What the bots of all users have collected. Everyone sees the names, but not the bots or accounts. */
    @GetMapping
    fun getLeaderboard() = leaderboard.entries()
}
