package io.github.cptobvs.lootpanel.instance

/** Published within the transaction that changes the instance. */
data class InstanceChanged(val instance: Instance)

data class InstanceDeleted(val instanceId: String, val userId: String)
