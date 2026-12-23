package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.user.CurrentUser

/** What the bots have achieved. */
interface ResultsService {
    fun points(instanceId: String, user: CurrentUser): PointsResponse

    fun drops(instanceId: String, user: CurrentUser): List<ClaimedDrop>

    fun freeGames(instanceId: String, user: CurrentUser): FreeGamesResponse

    /** Ticks off a code of a game, or takes that back. */
    fun markCode(instanceId: String, request: RedeemedCodeRequest, user: CurrentUser)
}
