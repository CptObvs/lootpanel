package io.github.cptobvs.lootpanel.log

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.github.cptobvs.lootpanel.user.UserRepository
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

/** Logs who changed what in the admin area. */
@Component
class AdminActionLog(private val users: UserRepository) :
    HandlerInterceptor,
    WebMvcConfigurer {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(this).addPathPatterns("/admin/**")
    }

    override fun afterCompletion(
        request: HttpServletRequest,
        response: HttpServletResponse,
        handler: Any,
        ex: Exception?,
    ) {
        if (request.method == HttpMethod.GET.name() || response.status >= HttpStatus.BAD_REQUEST.value()) return
        val user = SecurityContextHolder.getContext().authentication?.principal as? CurrentUser ?: return
        val name = users.findByIdOrNull(user.id)?.username ?: user.id
        logger.info("{}: {} {}", name, request.method, request.requestURI.removePrefix(request.contextPath))
    }
}
