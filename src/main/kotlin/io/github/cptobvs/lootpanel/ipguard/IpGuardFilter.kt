package io.github.cptobvs.lootpanel.ipguard

import io.github.cptobvs.lootpanel.common.ProblemWriter
import io.github.cptobvs.lootpanel.common.normalizeIp
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping

/** Turns banned addresses away and notices scanners, which try paths that LootPanel does not have. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class IpGuardFilter(
    private val bans: IpBanService,
    private val visitors: VisitorService,
    private val problems: ProblemWriter,
    @Qualifier("requestMappingHandlerMapping") private val mappings: RequestMappingHandlerMapping,
) : OncePerRequestFilter() {
    /** First part of all known paths, e.g. `instances`. */
    private val knownRoots: Set<String> by lazy {
        mappings.handlerMethods.keys.flatMap { it.patternValues }.map(::rootOf).toSet() + OTHER_ROOTS
    }

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val ipAddress = normalizeIp(request.remoteAddr)
        if (ipAddress == null) {
            chain.doFilter(request, response)
            return
        }
        if (bans.isBanned(ipAddress)) {
            problems.write(response, HttpStatus.FORBIDDEN, "Your address is banned")
            return
        }
        visitors.record(ipAddress)
        val path = request.requestURI.removePrefix(request.contextPath)
        if (rootOf(path) !in knownRoots && !isFromOtherSite(request)) bans.recordUnknownPath(ipAddress)
        chain.doFilter(request, response)
    }

    /** Otherwise any website could get its visitors banned with links to unknown paths. */
    private fun isFromOtherSite(request: HttpServletRequest) =
        request.getHeader("Sec-Fetch-Site") in setOf("cross-site", "same-site")

    private fun rootOf(path: String) = path.trimStart('/').substringBefore('/')

    private companion object {
        /** Open tabs of the former version keep asking for socket.io. That must not ban their users. */
        val OTHER_ROOTS = setOf("", "health", "docs", "swagger-ui", "favicon.ico", "error", "socket.io")
    }
}
