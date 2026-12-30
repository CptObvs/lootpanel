package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.bot.GameStore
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

    /** Returns when no bot is running any more. Fails if this takes too long. */
    fun stopAllAndWait()

    fun restartAll(): BulkResponse

    fun start(id: String, user: CurrentUser): InstanceResponse

    fun stop(id: String, user: CurrentUser): InstanceResponse

    fun restart(id: String, user: CurrentUser): InstanceResponse

    /** Let a running bot run for the full time again, counted from now. */
    fun extend(id: String, user: CurrentUser): InstanceResponse

    /** Only for the owner, as one bot at most. Pinning another one releases the first. */
    fun pin(id: String, user: CurrentUser, pinned: Boolean): InstanceResponse

    /** Open the login page of a store in the bot's browser. */
    fun openLogin(id: String, user: CurrentUser, store: GameStore): InstanceResponse

    /** The user has logged in to the store that is open. */
    fun confirmLogin(id: String, user: CurrentUser): InstanceResponse

    fun stats(id: String, user: CurrentUser): InstanceStats
}
