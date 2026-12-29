package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.config.AppProperties
import org.springframework.stereotype.Component
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket

/** Finds free ports on this machine for the web UIs of bots. */
@Component
class PortAllocator(private val properties: AppProperties) {
    fun findFreePort(reserved: Set<Int>): Int = (properties.bots.firstPort..MAX_PORT)
        .firstOrNull { it !in reserved && isFree(it) }
        ?: throw ConflictException("There is no free port from ${properties.bots.firstPort}")

    private fun isFree(port: Int) = try {
        ServerSocket(port, 1, InetAddress.getLoopbackAddress()).close()
        true
    } catch (_: IOException) {
        false
    }

    private companion object {
        const val MAX_PORT = 65_535
    }
}
