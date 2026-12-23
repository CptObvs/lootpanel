package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Whether a Kick miner is logged in. While a login is open, the user has to open the link on the phone,
 * where Kick's app shows the code.
 */
data class KickLogin(
    val signedIn: Boolean,
    val url: String? = null,
    val code: String? = null,
    val expiresAt: Instant? = null,
    /** Kick does not confirm the token of the user, or not any more. */
    val tokenFailed: Boolean = false,
)

/** What the running Kick miners tell about their login, by instance. */
@Component
class KickLogins {
    private data class Known(val startedAt: Instant?, val login: KickLogin)

    private val known = ConcurrentHashMap<String, Known>()

    /** Null as long as the bot has not told anything. */
    operator fun get(instance: Instance): KickLogin? = known[instance.id]
        ?.takeIf { instance.status == InstanceStatus.RUNNING && it.startedAt == instance.lastStartedAt }
        ?.login

    /** Returns whether something changed. */
    fun update(instance: Instance, login: KickLogin): Boolean {
        val previous = get(instance)
        known[instance.id] = Known(instance.lastStartedAt, login)
        return previous != login
    }
}
