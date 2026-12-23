package io.github.cptobvs.lootpanel.ipguard

interface IpBanService {
    fun isBanned(ipAddress: String): Boolean

    /** Count a request for something that does not exist. Too many of them ban the address for a while. */
    fun recordUnknownPath(ipAddress: String)

    fun list(): List<BannedIpResponse>

    fun ban(ipAddress: String, durationHours: Int, requestedFrom: String): BannedIpResponse

    fun unban(ipAddress: String)
}
