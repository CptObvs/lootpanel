package io.github.cptobvs.lootpanel.mine

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Everything is a POST, because looking already counts what the helpers have done meanwhile. */
@Tag(name = "Mine")
@RestController
@RequestMapping("/mine")
class MineController(private val mine: MineService) {
    /** Reports the hits since the last call, 0 to only look. */
    @PostMapping("/dig")
    fun digMine(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: DigRequest,
    ) = mine.dig(user.id, request.hits)

    @PostMapping("/helpers")
    fun hireHelper(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: HelperRequest,
    ) = mine.hire(user.id, request.helper, request.count)

    @PostMapping("/tool")
    fun buyTool(
        @AuthenticationPrincipal user: CurrentUser,
    ) = mine.buyTool(user.id)

    /** Teach the helpers of a kind something. */
    @PostMapping("/talents")
    fun buyTalent(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: TalentRequest,
    ) = mine.buyTalent(user.id, request.helper)

    @PostMapping("/perks")
    fun buyPerk(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: PerkRequest,
    ) = mine.buyPerk(user.id, request.perk)

    /** Each boss leaves a chest with a relic. */
    @PostMapping("/chests")
    fun openChests(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: ChestRequest,
    ) = mine.openChests(user.id, request.all)

    /** Takes the reward for the next step of a goal. */
    @PostMapping("/goals")
    fun claimGoal(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: GoalRequest,
    ) = mine.claimGoal(user.id, request.goal)

    @PostMapping("/drop")
    fun catchDrop(
        @AuthenticationPrincipal user: CurrentUser,
    ) = mine.catchDrop(user.id)

    /** All helpers join in for the next hits. */
    @PostMapping("/steam")
    fun startSteam(
        @AuthenticationPrincipal user: CurrentUser,
    ) = mine.startSteam(user.id)

    /** Digs in the shaft of all users, a metre for each coin. */
    @PostMapping("/shared")
    fun digShared(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: SharedDigRequest,
    ) = mine.digShared(user.id, request.coins)

    @PostMapping("/move-on")
    fun moveOn(
        @AuthenticationPrincipal user: CurrentUser,
    ) = mine.moveOn(user.id)
}
