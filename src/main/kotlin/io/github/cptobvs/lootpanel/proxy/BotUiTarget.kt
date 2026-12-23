package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.BadRequestException
import java.net.URI
import java.net.URISyntaxException

/**
 * Where a request for a bot's web UI has to go.
 *
 * @property publicPath path of the UI in the panel, without a trailing slash
 * @property pathAndQuery still encoded, as sent by the browser. The path starts with a slash.
 */
class BotUiTarget(val publicPath: String, port: Int, private val pathAndQuery: String) {
    private val authority = "$LOOPBACK_ADDRESS:$port"

    /** The bot's address as seen by itself. */
    val origin = "http://$authority"

    val httpUri get() = parse(origin + pathAndQuery)

    val webSocketUri get() = parse("ws://$authority$pathAndQuery")

    /** Bots believe to run at the root of their host: move their absolute URLs below the public path. */
    fun toPublicUrl(url: String): String {
        val path = if (url.startsWith("$origin/")) url.removePrefix(origin) else url
        val isRootRelative = path.startsWith("/") && !path.startsWith("//")
        val isPublic = path == publicPath || path.startsWith("$publicPath/")
        return if (isRootRelative && !isPublic) publicPath + path else path
    }

    private fun parse(uri: String): URI = try {
        URI(uri)
    } catch (_: URISyntaxException) {
        throw BadRequestException("Invalid URL")
    }

    companion object {
        private const val LOOPBACK_ADDRESS = "127.0.0.1"

        fun publicPath(contextPath: String, instanceId: String) = "$contextPath/instances/$instanceId/ui"
    }
}
