package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.PowerSaver
import io.github.cptobvs.lootpanel.instance.TwitchActivations
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Lets points miners run only while one of their streamers is live. */
@Component
class LiveSchedule(
    private val instances: InstanceRepository,
    private val saver: PowerSaver,
    private val activations: TwitchActivations,
    private val clock: Clock,
    builder: RestClient.Builder,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val http = builder.baseUrl("https://gql.twitch.tv").defaultHeader("Client-Id", PUBLIC_CLIENT_ID).build()

    /** By name in lower case. */
    private val lastLive = mutableMapOf<String, Instant>()

    @Scheduled(initialDelayString = INTERVAL, fixedDelayString = INTERVAL)
    fun check() {
        val bots = instances.findActive().filter { it.type == BotType.TWITCH_POINTS }
        val names = bots.filter(Instance::savesPower).flatMap(Instance::streamers).map(String::lowercase).distinct()
        val live = try {
            names.chunked(MAX_NAMES).flatMap(::ask)
        } catch (e: RestClientException) {
            // Without an answer everything stays as it is.
            logger.warn("Could not ask Twitch who is live: {}", e.message)
            return
        }
        apply(live)
    }

    /** @param live names in lower case */
    fun apply(live: List<String>) {
        val now = clock.instant()
        lastLive.values.removeIf { it < now - GRACE }
        live.forEach { lastLive[it] = now }
        saver.apply(BotType.TWITCH_POINTS, isSignedIn = { activations[it] == null }, hasWork = ::hasLiveStreamer)
    }

    private fun hasLiveStreamer(bot: Instance) = bot.streamers.any { it.lowercase() in lastLive }

    /** What everyone can see on Twitch, without a login. */
    private fun ask(names: List<String>): List<String> {
        val answer = http.post().body(mapOf("query" to QUERY, "variables" to mapOf("logins" to names)))
            .retrieve().body<Answer>()
        val users = answer?.data?.users ?: throw RestClientException("no list of users")
        return users.filterNotNull().filter { it.stream != null }.map { it.login.lowercase() }
    }

    private data class Answer(val data: Data?)

    private data class Data(val users: List<User?>?)

    private data class User(val login: String, val stream: Stream?)

    private data class Stream(val id: String)

    private companion object {
        const val INTERVAL = "\${app.bots.live-interval}"

        /** The one of twitch.tv itself, which every visitor sends. */
        const val PUBLIC_CLIENT_ID = "kimne78kx3ncx6brgo4mv6wki5h1ko"
        const val QUERY = "query(\$logins: [String!]!) { users(logins: \$logins) { login stream { id } } }"
        const val MAX_NAMES = 100

        /** Streams that break off mostly come back within minutes. */
        val GRACE: Duration = Duration.ofMinutes(10)
    }
}
