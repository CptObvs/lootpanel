package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.user.CurrentUser

interface InstanceService {
    /** Users see their own bots, admins see all. */
    fun list(user: CurrentUser): List<InstanceResponse>

    /** The bot with this id. Fails if it does not exist or belongs to someone else. */
    fun require(id: String, user: CurrentUser): Instance

    fun get(id: String, user: CurrentUser): InstanceResponse

    fun create(user: CurrentUser, request: CreateInstanceRequest): InstanceResponse

    fun update(id: String, user: CurrentUser, request: UpdateInstanceRequest): InstanceResponse

    /** Delete the bot with its container and all its files. */
    fun delete(id: String, user: CurrentUser)

    fun deleteAllOf(userId: String)

    fun stopAllOf(userId: String)

    /** Start all stopped bots, except those of blocked users. Returns how many. */
    fun startAll(): BulkResponse

    fun stopAll(): BulkResponse

    fun restartAll(): BulkResponse

    fun start(id: String, user: CurrentUser): InstanceResponse

    fun stop(id: String, user: CurrentUser): InstanceResponse

    fun restart(id: String, user: CurrentUser): InstanceResponse

    fun stats(id: String, user: CurrentUser): InstanceStats
}
