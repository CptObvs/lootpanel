package io.github.cptobvs.lootpanel.ipguard

interface VisitorService {
    fun record(ipAddress: String)

    /** The visitor is logged in. */
    fun recordUser(ipAddress: String, userId: String)

    /** Recent visitors, the latest first. */
    fun list(): List<ConnectedIpResponse>
}
