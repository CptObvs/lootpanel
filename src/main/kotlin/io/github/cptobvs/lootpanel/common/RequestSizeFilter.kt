package io.github.cptobvs.lootpanel.common

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.util.unit.DataSize
import org.springframework.web.filter.OncePerRequestFilter

/** Refuses large bodies, which would fill the memory: JSON is read completely, even before a login. */
@Component
class RequestSizeFilter(private val problems: ProblemWriter) : OncePerRequestFilter() {
    /** Bodies for the web UIs of bots are passed on in small parts. */
    override fun shouldNotFilter(request: HttpServletRequest) = BOT_UI_PATH.containsMatchIn(request.requestURI)

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) =
        when {
            request.contentLengthLong > MAX_BYTES -> {
                problems.write(response, HttpStatus.CONTENT_TOO_LARGE, "The request is too large")
            }

            // Comes without a length. Browsers always send one.
            request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null -> {
                problems.write(response, HttpStatus.LENGTH_REQUIRED, "The request needs a Content-Length")
            }

            else -> {
                chain.doFilter(request, response)
            }
        }

    private companion object {
        val MAX_BYTES = DataSize.ofMegabytes(1).toBytes()
        val BOT_UI_PATH = Regex("^[^?]*/instances/[^/]+/ui/")
    }
}
