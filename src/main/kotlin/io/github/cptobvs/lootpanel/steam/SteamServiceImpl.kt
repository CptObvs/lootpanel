package io.github.cptobvs.lootpanel.steam

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.GatewayTimeoutException
import io.github.cptobvs.lootpanel.cover.CoverRequest
import io.github.cptobvs.lootpanel.cover.CoverService
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceResponse
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
import io.github.cptobvs.lootpanel.instance.SteamState
import io.github.cptobvs.lootpanel.instance.SteamStates
import io.github.cptobvs.lootpanel.user.CurrentUser
import org.springframework.stereotype.Service
import java.time.Duration

@Service
class SteamServiceImpl(
    private val instances: InstanceService,
    private val client: SteamClient,
    private val states: SteamStates,
    private val games: SteamGameRepository,
    private val covers: CoverService,
    private val updates: InstanceUpdates,
) : SteamService {
    /** Keeps the current code if there is one. */
    override fun startLogin(instanceId: String, user: CurrentUser): InstanceResponse {
        val instance = requireRunning(instanceId, user)
        if (!refresh(instance).hasLogin()) {
            client.startLogin(instance)
            awaitLogin(instance)
        }
        return instances.get(instanceId, user)
    }

    override fun pause(instanceId: String, user: CurrentUser) = change(instanceId, user, client::pause)

    override fun resume(instanceId: String, user: CurrentUser) = change(instanceId, user, client::resume)

    override fun games(instanceId: String, user: CurrentUser): List<SteamGame> {
        require(instanceId, user)
        return games.findAll(instanceId).map {
            val page = "https://store.steampowered.com/app/${it.appId}"
            val cover = covers.pathFor(CoverRequest(GameStore.STEAM, it.name, page))
            SteamGame(it.appId, it.name, it.cardsLeft, it.cardsCollected, cover)
        }
    }

    private fun awaitLogin(instance: Instance) {
        repeat(LOGIN_CHECKS) {
            Thread.sleep(LOGIN_POLL)
            if (refresh(instance).hasLogin()) return
        }
        throw GatewayTimeoutException("Steam did not answer in time. Try again in a moment.")
    }

    private fun SteamState?.hasLogin() = this != null && (signedIn || qrUrl != null)

    private fun change(instanceId: String, user: CurrentUser, action: (Instance) -> Unit): InstanceResponse {
        val instance = requireRunning(instanceId, user)
        action(instance)
        refresh(instance)
        return instances.get(instanceId, user)
    }

    private fun refresh(instance: Instance): SteamState? {
        val state = client.read(instance).state ?: return null
        if (states.update(instance, state)) updates.publish(instance)
        return state
    }

    private fun requireRunning(instanceId: String, user: CurrentUser) =
        require(instanceId, user).apply { requireRunning() }

    private fun require(instanceId: String, user: CurrentUser): Instance =
        instances.require(instanceId, user).apply { requireType(BotType.STEAM) }

    private companion object {
        const val LOGIN_CHECKS = 30
        val LOGIN_POLL: Duration = Duration.ofMillis(500)
    }
}
