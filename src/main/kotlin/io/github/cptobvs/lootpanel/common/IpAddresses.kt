package io.github.cptobvs.lootpanel.common

import java.net.Inet6Address
import java.net.InetAddress

/** The usual spelling of an address, or null if it is none or belongs to this machine. */
fun normalizeIp(text: String): String? {
    val address = try {
        // Unlike getByName, this never asks a DNS server.
        InetAddress.ofLiteral(text)
    } catch (_: IllegalArgumentException) {
        return null
    }
    return address.takeUnless { it.isLoopbackAddress || it.isAnyLocalAddress }?.hostAddress
}

fun isPublicIp(address: String): Boolean = InetAddress.ofLiteral(address).let {
    !it.isSiteLocalAddress &&
        !it.isLinkLocalAddress &&
        !it.isMulticastAddress &&
        address.take(2) !in PRIVATE_IPV6_PREFIXES
}

/** Unique local addresses, e.g. fd12:3456::1 */
private val PRIVATE_IPV6_PREFIXES = setOf("fc", "fd")

/** What usually belongs to one visitor: an IPv4 address, but a whole /64 network of IPv6 addresses. */
fun visitorNetwork(address: String): String {
    val ip = InetAddress.ofLiteral(address)
    return if (ip is Inet6Address) ip.address.take(IPV6_NETWORK_BYTES).joinToString(":") else address
}

private const val IPV6_NETWORK_BYTES = 8
