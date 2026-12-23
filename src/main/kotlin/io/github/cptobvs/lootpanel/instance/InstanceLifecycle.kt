package io.github.cptobvs.lootpanel.instance

/** Moves instances between their states. Docker does the slow part in the background. */
interface InstanceLifecycle {
    fun start(id: String): Instance

    fun stop(id: String): Instance

    fun restart(id: String): Instance

    /** Stop the bot because of an error and tell the user. Does nothing if it was started anew or stopped since [observed]. */
    fun fail(observed: Instance, error: String)

    /** Remove the container, the files and the database entry. */
    fun delete(id: String)

    /** Compare an instance that nobody is working on with its container, e.g. after a restart of the server. */
    fun reconcile(observed: Instance, isRunning: Boolean)
}
