package io.github.cptobvs.lootpanel.proxy

import io.github.cptobvs.lootpanel.common.BadGatewayException
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.CacheControl
import org.springframework.http.HttpHeaders
import org.springframework.util.unit.DataSize
import java.io.IOException
import java.io.InputStream
import java.net.http.HttpResponse
import java.util.zip.GZIPInputStream
import kotlin.jvm.optionals.getOrNull

/** Answers the browser with a bot's response, adapted to the public path of the UI. */
class BotResponseWriter(private val target: BotUiTarget, private val isSecure: Boolean) {
    private val rewriter = ContentRewriter(target)

    fun write(source: HttpResponse<InputStream>, response: HttpServletResponse) {
        // Has to be read first: errors can only be reported as long as the response is untouched.
        val text = RewritableText.of(source.header(HttpHeaders.CONTENT_TYPE))?.let { type ->
            rewriter.rewrite(type, translateBotErrors { readText(source) })
        }
        response.status = source.statusCode()
        source.headers().map().forEach { (name, values) ->
            if (name.lowercase() !in HOP_BY_HOP_HEADERS) {
                values.forEach { response.addHeader(name, adaptHeader(name, it)) }
            }
        }
        if (text == null) {
            stream(source.body(), response)
        } else {
            OUTDATED_BY_REWRITING.forEach { response.setHeader(it, null) }
            response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().headerValue)
            response.characterEncoding = Charsets.UTF_8.name()
            response.outputStream.write(text.toByteArray())
        }
    }

    private fun adaptHeader(name: String, value: String): String = when (name.lowercase()) {
        "location" -> target.toPublicUrl(value)
        "set-cookie" -> adaptCookie(value)
        "content-security-policy" -> rewriter.allowShim(value)
        else -> value
    }

    /** Limits a cookie to the bot's UI. Otherwise the browser would send it to the panel and to other bots. */
    private fun adaptCookie(cookie: String): String {
        val parts = cookie.split(";").map(String::trim)
        val attributes = parts.drop(1).associateBy { it.substringBefore("=").trim().lowercase() }
        val path = attributes[COOKIE_PATH]?.substringAfter("=", "")?.trim()?.takeIf { it.startsWith("/") } ?: "/"
        val kept = attributes.filterKeys { it != COOKIE_PATH && it != COOKIE_DOMAIN && it != COOKIE_SECURE }.values
        val secure = COOKIE_SECURE.takeIf { isSecure || it in attributes }
        return (listOf(parts.first()) + kept + "$COOKIE_PATH=${target.toPublicUrl(path)}" + listOfNotNull(secure))
            .joinToString("; ")
    }

    private fun readText(source: HttpResponse<InputStream>): String {
        val bytes = readLimited(source.body())
        val isCompressed = source.header(HttpHeaders.CONTENT_ENCODING).equals(GZIP, ignoreCase = true)
        // Answers to HEAD requests announce a compression, but are empty.
        if (!isCompressed || bytes.isEmpty()) return String(bytes)
        return String(readLimited(GZIPInputStream(bytes.inputStream())))
    }

    private fun readLimited(stream: InputStream): ByteArray {
        val bytes = stream.readNBytes(MAX_TEXT_BYTES + 1)
        if (bytes.size > MAX_TEXT_BYTES) throw BadGatewayException("The bot's page is too large")
        return bytes
    }

    /** Every part is sent on at once, as it may be an event the browser waits for. */
    private fun stream(body: InputStream, response: HttpServletResponse) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = try {
                body.read(buffer)
            } catch (e: IOException) {
                // Spring would take an IOException for a lost browser and end the response as if it were complete.
                throw IllegalStateException("The bot broke off its response: ${e.message}")
            }
            if (count < 0) break
            response.outputStream.write(buffer, 0, count)
            response.flushBuffer()
        }
    }

    private fun HttpResponse<*>.header(name: String): String? = headers().firstValue(name).getOrNull()

    private companion object {
        const val GZIP = "gzip"
        const val COOKIE_PATH = "path"
        const val COOKIE_DOMAIN = "domain"
        const val COOKIE_SECURE = "secure"
        val MAX_TEXT_BYTES = DataSize.ofMegabytes(16).toBytes().toInt()
        val OUTDATED_BY_REWRITING =
            listOf(HttpHeaders.CONTENT_LENGTH, HttpHeaders.CONTENT_ENCODING, HttpHeaders.ETAG)
    }
}
