package io.github.cptobvs.lootpanel.ipguard

interface VisitorService {
    fun record(ipAddress: String)

    /** Recent visitors, the latest first. */
    fun list(): List<ConnectedIpResponse>
}
