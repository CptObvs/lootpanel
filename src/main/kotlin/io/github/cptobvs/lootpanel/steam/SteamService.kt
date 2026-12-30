package io.github.cptobvs.lootpanel.steam

import io.github.cptobvs.lootpanel.instance.InstanceResponse
import io.github.cptobvs.lootpanel.user.CurrentUser

interface SteamService {
    fun startLogin(instanceId: String, user: CurrentUser): InstanceResponse

    fun pause(instanceId: String, user: CurrentUser): InstanceResponse

    fun resume(instanceId: String, user: CurrentUser): InstanceResponse

    fun games(instanceId: String, user: CurrentUser): List<SteamGame>
}

/** @property cover path of the picture */
data class SteamGame(
    val appId: Long,
    val name: String,
    val cardsLeft: Int,
    /** Since the bot exists. */
    val cardsCollected: Int,
    val cover: String,
)
