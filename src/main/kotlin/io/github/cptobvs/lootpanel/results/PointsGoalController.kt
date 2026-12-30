package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Results")
@RestController
@RequestMapping("/instances/{id}/streamers/{streamer}")
class PointsGoalController(private val goals: PointsGoalService) {
    /** What viewers can get for points on the channel right now, the cheapest first. */
    @GetMapping("/rewards")
    fun getRewards(
        @PathVariable id: String,
        @PathVariable streamer: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = goals.rewards(id, streamer, user)

    @PutMapping("/goal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun setGoal(
        @PathVariable id: String,
        @PathVariable streamer: String,
        @Valid @RequestBody request: PointsGoalRequest,
        @AuthenticationPrincipal user: CurrentUser,
    ) = goals.set(id, streamer, request, user)

    @DeleteMapping("/goal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removeGoal(
        @PathVariable id: String,
        @PathVariable streamer: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = goals.remove(id, streamer, user)
}
