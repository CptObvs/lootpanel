package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.user.CurrentUser

/** Looks at running Twitch bots. */
interface TwitchNowService {
    fun now(instanceId: String, user: CurrentUser): TwitchNow

    /** Only for the drops miner. It goes back to choosing by itself when it starts again. */
    fun watch(instanceId: String, request: ChannelRequest, user: CurrentUser)
}
