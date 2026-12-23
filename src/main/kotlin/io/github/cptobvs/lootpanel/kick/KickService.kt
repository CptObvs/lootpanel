package io.github.cptobvs.lootpanel.kick

import io.github.cptobvs.lootpanel.instance.InstanceResponse
import io.github.cptobvs.lootpanel.user.CurrentUser

interface KickService {
    fun startLogin(instanceId: String, user: CurrentUser): InstanceResponse

    fun setToken(instanceId: String, user: CurrentUser, token: String): InstanceResponse

    fun games(instanceId: String, user: CurrentUser): List<String>
}
