package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.twitch.ChannelReward
import io.github.cptobvs.lootpanel.twitch.TwitchClient
import io.github.cptobvs.lootpanel.user.CurrentUser
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.client.RestClientException
import java.time.Clock

@Service
class PointsGoalServiceImpl(
    private val instances: InstanceService,
    private val twitch: TwitchClient,
    private val reader: PointsReader,
    private val goals: PointsGoalRepository,
    private val bots: InstanceRepository,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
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

    @Transactional
    override fun set(instanceId: String, streamer: String, request: PointsGoalRequest, user: CurrentUser) {
        val bot = lock(instanceId)
        val name = require(instanceId, streamer, user)
        val points = reader.read(instanceId).streamers[name]?.points ?: 0
        if (goals.findAll(instanceId)[name]?.cost != request.cost) applyAtNextStart(bot)
        // Whoever has enough already sees that and needs no message.
        goals.save(instanceId, name, PointsGoal(request.title, request.cost, reached = points >= request.cost))
    }

    @Transactional
    override fun remove(instanceId: String, streamer: String, user: CurrentUser) {
        val bot = lock(instanceId)
        goals.remove(instanceId, require(instanceId, streamer, user))
        applyAtNextStart(bot)
    }

    /** Before anything else reads the bot, so that no older state is saved. */
    private fun lock(id: String): Instance = bots.findLockedById(id) ?: throw NotFoundException("Instance not found")

    /** The miner reads the goals when it starts. */
    private fun applyAtNextStart(bot: Instance) {
        bot.settingsChangedAt = clock.instant()
        events.publishEvent(InstanceChanged(bot))
    }

    /** Returns the name in lower case. */
    private fun require(instanceId: String, streamer: String, user: CurrentUser): String {
        val instance = instances.require(instanceId, user)
        instance.requireType(BotType.TWITCH_POINTS)
        return instance.streamers.find { it.equals(streamer, ignoreCase = true) }?.lowercase()
            ?: throw NotFoundException("Streamer not found")
    }
}
