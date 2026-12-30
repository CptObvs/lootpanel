package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.twitch.ChannelReward
import io.github.cptobvs.lootpanel.twitch.TwitchClient
import io.github.cptobvs.lootpanel.user.CurrentUser
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClientException

@Service
class PointsGoalServiceImpl(
    private val instances: InstanceService,
    private val twitch: TwitchClient,
    private val reader: PointsReader,
    private val goals: PointsGoalRepository,
) : PointsGoalService {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun rewards(instanceId: String, streamer: String, user: CurrentUser): List<ChannelReward> {
        val name = require(instanceId, streamer, user)
        return try {
            twitch.rewards(name)
        } catch (e: RestClientException) {
            logger.warn("Could not ask Twitch for the rewards of a channel: {}", e.message)
            throw BadGatewayException("Twitch did not answer. Please try again later.")
        }
    }

    override fun set(instanceId: String, streamer: String, request: PointsGoalRequest, user: CurrentUser) {
        val name = require(instanceId, streamer, user)
        val points = reader.read(instanceId).streamers[name]?.points ?: 0
        // Whoever has enough already sees that and needs no message.
        goals.save(instanceId, name, PointsGoal(request.title, request.cost, reached = points >= request.cost))
    }

    override fun remove(instanceId: String, streamer: String, user: CurrentUser) {
        goals.remove(instanceId, require(instanceId, streamer, user))
    }

    /** Returns the name in lower case. */
    private fun require(instanceId: String, streamer: String, user: CurrentUser): String {
        val instance = instances.require(instanceId, user)
        instance.requireType(BotType.TWITCH_POINTS)
        return instance.streamers.find { it.equals(streamer, ignoreCase = true) }?.lowercase()
            ?: throw NotFoundException("Streamer not found")
    }
}
