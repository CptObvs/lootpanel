package io.github.cptobvs.lootpanel.security

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Account")
@RestController
@RequestMapping("/auth")
class AuthController(private val authService: AuthService) {
    /** Log in. A form instead of JSON, so that the login of the API docs works. */
    @SecurityRequirements
    @PostMapping("/token", consumes = [MediaType.APPLICATION_FORM_URLENCODED_VALUE])
    fun login(
        @RequestParam username: String,
        @RequestParam password: String,
        request: HttpServletRequest,
    ) =
        authService.login(username, password, request.remoteAddr)

    @SecurityRequirements
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    fun register(
        @Valid @RequestBody body: RegisterRequest,
        request: HttpServletRequest,
    ) =
        authService.register(body, request.remoteAddr)

    @GetMapping("/me")
    fun me(
        @AuthenticationPrincipal user: CurrentUser,
    ) = authService.profile(user.id)

    @PostMapping("/change-password")
    fun changePassword(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody body: ChangePasswordRequest,
    ) =
        authService.changePassword(user.id, body)

    @PostMapping("/change-username")
    fun changeUsername(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody body: ChangeUsernameRequest,
    ) =
        authService.changeUsername(user.id, body.username)
}
