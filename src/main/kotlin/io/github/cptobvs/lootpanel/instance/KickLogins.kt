package io.github.cptobvs.lootpanel.instance

import org.springframework.stereotype.Component
import java.time.Instant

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
class KickLogins : PerRun<KickLogin>()
