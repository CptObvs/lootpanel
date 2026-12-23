package io.github.cptobvs.lootpanel.instance

/** Regularly looks at running bots of some types for something that the user should know. */
interface InstanceWatcher {
    val types: Set<String>

    fun check(instance: Instance)
}
