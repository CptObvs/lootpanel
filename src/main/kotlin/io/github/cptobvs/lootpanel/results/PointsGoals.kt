package io.github.cptobvs.lootpanel.results

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Size

/** @property title null if the owner only wants to have that many points */
data class PointsGoal(val title: String?, val cost: Long, val reached: Boolean)

data class PointsGoalRequest(
    @field:Size(min = 1, max = MAX_TITLE) val title: String?,
    @field:Min(1) @field:Max(MAX_COST) val cost: Long,
) {
    private companion object {
        const val MAX_TITLE = 100
        const val MAX_COST = 1_000_000_000L
    }
}
