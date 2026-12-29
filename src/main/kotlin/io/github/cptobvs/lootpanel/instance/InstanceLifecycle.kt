package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.bot.GameStore

/** Moves instances between their states. Docker does the slow part in the background. */
interface InstanceLifecycle {
    fun start(id: String): Instance

    /** Also ends the waiting for drops. */
    fun stop(id: String): Instance

    fun restart(id: String): Instance

    /** Start only the bot's browser with the login page of a store. A normal start or restart ends this. */
    fun openLogin(id: String, store: GameStore): Instance

    /** Stop the bot because of an error and tell the user. Does nothing if it was started anew or stopped since [observed]. */
    fun fail(observed: Instance, error: String)

    /** Stop the bot because its time is over, under the same conditions, and tell the user. */
    fun expire(observed: Instance)

    /** Stop the bot until there are drops for it, under the same conditions. */
    fun pause(observed: Instance)

    /** Start a bot that waits for drops. If that fails, it goes on waiting. */
    fun resume(id: String): Instance

    /** Remove the container, the files and the database entry. */
    fun delete(id: String)

    /** Compare an instance that nobody is working on with its container, e.g. after a restart of the server. */
    fun reconcile(observed: Instance, isRunning: Boolean)
}
