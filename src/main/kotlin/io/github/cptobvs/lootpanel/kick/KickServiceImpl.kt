package io.github.cptobvs.lootpanel.kick

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceChanged
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.InstanceResponse
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.instance.KickLogins
import io.github.cptobvs.lootpanel.user.CurrentUser
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate

@Service
class KickServiceImpl(
    private val instances: InstanceService,
    private val repository: InstanceRepository,
    private val client: KickClient,
    private val logins: KickLogins,
    private val campaigns: KickCampaigns,
    private val events: ApplicationEventPublisher,
    private val transaction: TransactionTemplate,
) : KickService {
    override fun startLogin(instanceId: String, user: CurrentUser): InstanceResponse {
        val instance = require(instanceId, user)
        instance.requireRunning()
        if (instance.kickToken != null) return restartWith(instance, token = null, user)
        if (logins.update(instance, client.startLogin(instance))) {
            transaction.executeWithoutResult { events.publishEvent(InstanceChanged(instance)) }
        }
        return instances.get(instanceId, user)
    }

    override fun setToken(instanceId: String, user: CurrentUser, token: String): InstanceResponse {
        val instance = require(instanceId, user)
        instance.requireRunning()
        return restartWith(instance, token, user)
    }

    override fun games(instanceId: String, user: CurrentUser): List<String> {
        require(instanceId, user)
        return campaigns.read(instanceId).filter { it.isOpen && it.game.isNotEmpty() }
            .map(KickCampaign::game).distinct().sortedBy(String::lowercase)
    }

    private fun restartWith(instance: Instance, token: String?, user: CurrentUser): InstanceResponse {
        transaction.executeWithoutResult { repository.findLockedById(instance.id)?.kickToken = token }
        return instances.restart(instance.id, user)
    }

    private fun require(instanceId: String, user: CurrentUser): Instance =
        instances.require(instanceId, user).apply { requireType(BotType.KICK_DROPS) }
}
