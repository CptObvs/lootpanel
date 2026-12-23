package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.user.CurrentUser

fun interface BotUiLocator {
    /**
     * Port of the running bot's web UI on 127.0.0.1.
     * Throws an ApiException if there is none or the user may not open it.
     */
    fun requirePort(instanceId: String, user: CurrentUser): Int
}
