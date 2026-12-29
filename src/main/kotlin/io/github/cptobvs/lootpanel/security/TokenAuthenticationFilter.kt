package io.github.cptobvs.lootpanel.security

import io.github.cptobvs.lootpanel.user.UserActivity
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter

/** Logs the user of a valid `Authorization: Bearer` header in for this request. */
class TokenAuthenticationFilter(
    private val tokens: TokenService,
    private val activity: UserActivity,
) : OncePerRequestFilter() {
    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val token = request.getHeader(HttpHeaders.AUTHORIZATION)
            ?.takeIf { it.startsWith(BEARER, ignoreCase = true) }
            ?.substring(BEARER.length)
        val user = token?.let(tokens::verifyAccessToken)
        if (user != null) {
            activity.record(user.id, request.remoteAddr)
            val permissions = user.role.permissions.map { SimpleGrantedAuthority(it.name) }
            SecurityContextHolder.getContext().authentication =
                UsernamePasswordAuthenticationToken.authenticated(user, null, permissions)
        }
        chain.doFilter(request, response)
    }

    private companion object {
        const val BEARER = "Bearer "
    }
}
