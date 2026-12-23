package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.ForbiddenException
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.user.CurrentUser
import org.springframework.stereotype.Component

@Component
class InstanceBotUiLocator(private val instances: InstanceService, private val bots: Bots) : BotUiLocator {
    override fun requirePort(instanceId: String, user: CurrentUser): Int {
        val instance = instances.require(instanceId, user)
        // The owner controls the content of the page. An admin who opens it could lose the token to its scripts.
        if (instance.userId != user.id) throw ForbiddenException("Only the owner can open the web interface of a bot")
        instance.requireRunning()
        return instance.port?.takeIf { bots[instance.type].webUi != null }
            ?: throw ConflictException("This bot has no web UI")
    }

    override fun queryOf(instanceId: String, user: CurrentUser) =
        bots[instances.require(instanceId, user).type].webUi?.query.orEmpty()
}
