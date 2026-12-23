package io.github.cptobvs.lootpanel.security

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.github.cptobvs.lootpanel.user.User

interface TokenService {
    /** Token for the API. */
    fun createAccessToken(user: User): String

    /** Token that only opens the web UI of one instance. */
    fun createUiToken(userId: String, instanceId: String): String

    /** Proves for a moment that the user may open the web UI. It becomes part of a URL. */
    fun createUiTicket(userId: String, instanceId: String): String

    /** The token's user, or null if it is invalid, expired or revoked. */
    fun verifyAccessToken(token: String): CurrentUser?

    fun verifyUiToken(token: String, instanceId: String): CurrentUser?

    fun verifyUiTicket(ticket: String, instanceId: String): CurrentUser?
}
