package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.twitch.ChannelReward
import io.github.cptobvs.lootpanel.user.CurrentUser

/** What users save their channel points for. LootPanel only tells them when they have enough, it never spends any. */
interface PointsGoalService {
    fun rewards(instanceId: String, streamer: String, user: CurrentUser): List<ChannelReward>

    fun set(instanceId: String, streamer: String, request: PointsGoalRequest, user: CurrentUser)

    fun remove(instanceId: String, streamer: String, user: CurrentUser)
}
