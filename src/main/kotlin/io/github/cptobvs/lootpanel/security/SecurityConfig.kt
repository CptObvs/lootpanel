package io.github.cptobvs.lootpanel.security

import io.github.cptobvs.lootpanel.common.ProblemWriter
import io.github.cptobvs.lootpanel.user.Permission
import io.github.cptobvs.lootpanel.user.UserActivity
import jakarta.servlet.DispatcherType
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.ProviderNotFoundException
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter

@Configuration
class SecurityConfig {
    /** The web UIs of the bots check their own cookie and send their own security headers. */
    @Bean
    @Order(1)
    fun botUiSecurity(http: HttpSecurity): SecurityFilterChain {
        http {
            securityMatcher(*BOT_UI_PATHS)
            authorizeHttpRequests { authorize(anyRequest, permitAll) }
            csrf { disable() }
            sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
        }
        http.headers(HeadersConfigurer<HttpSecurity>::disable)
        return http.build()
    }

    @Bean
    @Order(2)
    fun apiSecurity(
        http: HttpSecurity,
        tokens: TokenService,
        activity: UserActivity,
        problems: ProblemWriter,
    ): SecurityFilterChain {
        http {
            authorizeHttpRequests {
                // Error pages belong to requests that were checked before.
                authorize({ it.dispatcherType == DispatcherType.ERROR }, permitAll)
                PUBLIC_PATHS.forEach { authorize(it, permitAll) }
                authorize(HttpMethod.GET, "/covers/*", permitAll)
                authorize(HttpMethod.POST, "/auth/token", permitAll)
                authorize(HttpMethod.POST, "/auth/register", permitAll)
                authorize(HttpMethod.POST, "/auth/request-access", permitAll)
                authorize(HttpMethod.POST, "/auth/request-password", permitAll)
                // Spring answers them like GET, which would start streams that nobody reads.
                authorize(HttpMethod.HEAD, "/**", denyAll)
                authorize("/admin/users/**", hasAuthority(Permission.MANAGE_USERS.name))
                authorize("/admin/bots/**", hasAuthority(Permission.ACCESS_ALL_BOTS.name))
                authorize("/admin/**", hasAuthority(Permission.MANAGE_SERVER.name))
                authorize(anyRequest, authenticated)
            }
            addFilterBefore<UsernamePasswordAuthenticationFilter>(TokenAuthenticationFilter(tokens, activity))
            // Tokens are sent in a header, which other sites cannot do.
            csrf { disable() }
            formLogin { disable() }
            httpBasic { disable() }
            logout { disable() }
            sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
            exceptionHandling {
                authenticationEntryPoint = AuthenticationEntryPoint { _, response, _ ->
                    problems.write(response, HttpStatus.UNAUTHORIZED, "Invalid or expired token")
                }
                accessDeniedHandler = AccessDeniedHandler { _, response, _ ->
                    problems.write(response, HttpStatus.FORBIDDEN, "You are not allowed to do this")
                }
            }
        }
        return http.build()
    }

    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    /** Replaces Spring Boot's default user, there is no other login than the token endpoint. */
    @Bean
    fun authenticationManager() = AuthenticationManager { throw ProviderNotFoundException("Only tokens are accepted") }

    private companion object {
        val BOT_UI_PATHS = arrayOf("/instances/*/ui/**", "/instances/*/ui-login")
        val PUBLIC_PATHS = listOf("/health", "/docs", "/swagger-ui/**", "/openapi.json/**")
    }
}
