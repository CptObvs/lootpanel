package io.github.cptobvs.lootpanel.kick

import com.fasterxml.jackson.annotation.JsonProperty
import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceLifecycle
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.instance.KickLogins
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** What Kick tells everyone about a campaign. */
data class PublicCampaign(
    val category: Named?,
    @param:JsonProperty("starts_at") val startsAt: Instant,
    @param:JsonProperty("ends_at") val endsAt: Instant,
    val rewards: List<Reward>?,
) {
    data class Named(val name: String)

    data class Reward(val id: String)
}

/** Lets Kick miners run only while there are drops for them. */
@Component
class KickSchedule(
    private val instances: InstanceRepository,
    private val lifecycle: InstanceLifecycle,
    private val logins: KickLogins,
    private val campaigns: KickCampaigns,
    private val clock: Clock,
    builder: RestClient.Builder,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val http = builder.baseUrl("https://web.kick.com").build()

    @Scheduled(initialDelayString = INTERVAL, fixedDelayString = INTERVAL)
    fun check() {
        val answer = try {
            http.get().uri("/api/v1/drops/campaigns").retrieve().body<Answer>()?.data
        } catch (e: RestClientException) {
            logger.warn("Could not ask Kick for drops: {}", e.message)
            null
        }
        // Without an answer everything stays as it is.
        answer?.let(::apply)
    }

    fun apply(all: List<PublicCampaign>) {
        val now = clock.instant()
        val open = all.filter { it.startsAt <= now && now < it.endsAt }
        instances.findByStatusAndWaitsForDropsTrue(InstanceStatus.STOPPED).forEach {
            when {
                it.expiresAt?.isBefore(now) == true -> lifecycle.expire(it)
                !it.dropsOnly || hasDrops(it, open) -> resume(it)
            }
        }
        instances.findByStatus(InstanceStatus.RUNNING)
            .filter { it.type == BotType.KICK_DROPS && it.dropsOnly && isSettled(it, now) && !hasDrops(it, open) }
            .forEach(lifecycle::pause)
    }

    private fun resume(instance: Instance) = try {
        val _ = lifecycle.resume(instance.id)
    } catch (_: ConflictException) {
        // Its owner was faster.
    }

    /** The user can still log in, and the bot had time to find out what it already has. */
    private fun isSettled(instance: Instance, now: Instant) =
        logins[instance]?.signedIn == true && instance.lastStartedAt?.isBefore(now - SETTLING_TIME) == true

    private fun hasDrops(instance: Instance, open: List<PublicCampaign>): Boolean {
        val wanted = open.filter { campaign ->
            instance.games.isEmpty() || instance.games.any { it.equals(campaign.category?.name, ignoreCase = true) }
        }
        val collected = campaigns.read(instance.id).flatMapTo(mutableSetOf(), KickCampaign::collected)
        // Campaigns can get further rewards while they are open.
        return wanted.any { campaign -> campaign.rewards.orEmpty().any { it.id !in collected } }
    }

    private data class Answer(val data: List<PublicCampaign>?)

    private companion object {
        const val INTERVAL = "\${app.bots.kick-interval}"
        val SETTLING_TIME: Duration = Duration.ofMinutes(15)
    }
}
