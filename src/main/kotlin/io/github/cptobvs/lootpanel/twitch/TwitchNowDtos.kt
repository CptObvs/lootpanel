package io.github.cptobvs.lootpanel.twitch

import java.time.Instant

/**
 * What a Twitch bot does right now. Empty while it is off or does not tell.
 *
 * @property watching the streams that count, two at most
 * @property campaign the drops that it is collecting
 * @property channels others that the user may choose instead, only for the drops miner
 * @property chosen whether the user has chosen the channel
 */
data class TwitchNow(
    val watching: List<WatchedChannel> = emptyList(),
    val campaign: DropCampaign? = null,
    val channels: List<WatchedChannel> = emptyList(),
    val chosen: Boolean = false,
)

/** @property id only known by the drops miner */
data class WatchedChannel(val name: String, val id: Long?, val game: String?, val viewers: Int?)

/** @property drops in the order in which the bot gets them */
data class DropCampaign(val name: String, val game: String, val endsAt: Instant?, val drops: List<DropProgress>)

data class DropProgress(val reward: String, val minutes: Int, val requiredMinutes: Int, val claimed: Boolean)

/** @property channelId null to let the bot choose again */
data class ChannelRequest(val channelId: Long?)
