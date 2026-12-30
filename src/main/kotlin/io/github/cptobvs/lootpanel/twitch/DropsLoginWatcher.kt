package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.instance.DropsLogins
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.instance.PerRun
import io.github.cptobvs.lootpanel.notification.StoreNeedsUser
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.proxy.BotUiClient
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpRequest.BodyPublishers
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Notices when a drops miner has lost its Twitch login. It keeps running then, but does nothing. */
@Component
class DropsLoginWatcher(
    private val http: BotUiClient,
    private val json: JsonMapper,
    private val logins: DropsLogins,
    private val bots: Bots,
    private val updates: InstanceUpdates,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : InstanceWatcher {
    override val types = setOf(BotType.TWITCH_DROPS)

    /** @property since when the login has been missing, null if it is not */
    private data class Progress(val since: Instant?, val reported: Boolean)

    private val progress = PerRun<Progress>()

    override fun check(instance: Instance) {
        val signedIn = isSignedIn(instance) ?: return
        val before = progress[instance]
        val now = clock.instant()
        val since = if (signedIn) null else before?.since ?: now
        val isMissing = since != null && since <= now - PATIENCE
        val wasReported = before?.reported == true
        progress.update(instance, Progress(since, wasReported || isMissing))

        if (!logins.update(instance, isMissing.takeIf { it })) return
        // Once per run is enough.
        if (updates.publish(instance) && isMissing && !wasReported) {
            val notification = StoreNeedsUser(bots.nameOf(instance), "Twitch")
            events.publishEvent(UserNotification(instance.userId, notification, instance.id))
        }
    }

    /** Null if the miner does not tell, for example because its owner has set a password for its page. */
    private fun isSignedIn(instance: Instance): Boolean? {
        val port = instance.port ?: return null
        val uri = URI("http://127.0.0.1:$port/api/status")
        val method = HttpMethod.GET.name()
        val response = http.fetch(uri, method, HttpHeaders(), BodyPublishers.noBody(), TIMEOUT, MAX_BYTES)
        if (response.statusCode() != HttpStatus.OK.value()) return null
        val login = try {
            json.readTree(response.body()).path("login")
        } catch (_: JacksonException) {
            return null
        }
        return when {
            // Only there while the miner waits for the user.
            login.path("import_pending").asBoolean(false) -> false

            login.path("user_id").isIntegralNumber -> true

            else -> null
        }
    }

    private companion object {
        const val MAX_BYTES = 64L * 1024

        /** Short, because the bots are checked one after the other. */
        val TIMEOUT: Duration = Duration.ofSeconds(5)

        /** After a start, the miner first restores its last login. */
        val PATIENCE: Duration = Duration.ofMinutes(3)
    }
}
