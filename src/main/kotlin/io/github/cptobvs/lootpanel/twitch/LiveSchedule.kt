package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.MissingStreamers
import io.github.cptobvs.lootpanel.instance.PowerSaver
import io.github.cptobvs.lootpanel.instance.TwitchActivations
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClientException
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Lets points miners run only while one of their streamers is live, and finds names that Twitch does not know. */
@Component
class LiveSchedule(
    private val instances: InstanceRepository,
    private val saver: PowerSaver,
    private val activations: TwitchActivations,
    private val clock: Clock,
    private val twitch: TwitchClient,
    private val missing: MissingStreamers,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** By name in lower case. */
    private val lastLive = mutableMapOf<String, Instant>()

    @Scheduled(initialDelayString = INTERVAL, fixedDelayString = INTERVAL)
    fun check() {
        val bots = instances.findActive().filter { it.type == BotType.TWITCH_POINTS }
        val names = bots.flatMap { it.streamers + listOfNotNull(it.twitchUsername) }.map(String::lowercase).distinct()
        val channels = try {
            twitch.channels(names)
        } catch (e: RestClientException) {
            // Without an answer everything stays as it is.
            logger.warn("Could not ask Twitch who is live: {}", e.message)
            return
        }
        missing.update(names.toSet() - channels.keys)
        apply(channels.filterValues { isLive -> isLive }.keys)
    }

    /** @param live names in lower case */
    fun apply(live: Set<String>) {
        val now = clock.instant()
        lastLive.values.removeIf { it < now - GRACE }
        live.forEach { lastLive[it] = now }
        saver.apply(
            BotType.TWITCH_POINTS,
            canSleep = { activations[it] == null && !hasLiveStreamer(it) },
            mustWake = ::hasLiveStreamer,
        )
    }

    private fun hasLiveStreamer(bot: Instance) = bot.streamers.any { it.lowercase() in lastLive }

    private companion object {
        const val INTERVAL = "\${app.bots.live-interval}"

        /** Streams that break off mostly come back within minutes. */
        val GRACE: Duration = Duration.ofMinutes(10)
    }
}
