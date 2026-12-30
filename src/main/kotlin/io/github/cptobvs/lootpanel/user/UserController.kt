package io.github.cptobvs.lootpanel.user

import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Admin")
@RestController
@RequestMapping("/admin/users")
class UserController(private val userService: UserService) {
    @GetMapping
    fun listUsers() = userService.list()

    /** Create a user without an invite code. Returns the generated password. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createUser(
        @Valid @RequestBody request: CreateUserRequest,
    ) = GeneratedPasswordResponse(userService.create(request.username))

    @PatchMapping("/{id}/role")
    fun updateRole(
        @PathVariable id: String,
        @RequestBody request: UpdateRoleRequest,
    ) =
        userService.updateRole(id, request.role)

    @PatchMapping("/{id}/limits")
    fun updateLimits(
        @PathVariable id: String,
        @Valid @RequestBody request: UpdateLimitsRequest,
    ) =
        userService.updateLimits(id, request)

    /** Blocking logs the user out everywhere and stops their bots. */
    @PatchMapping("/{id}/blocked")
    fun updateBlocked(
        @PathVariable id: String,
        @RequestBody request: UpdateBlockedRequest,
        @AuthenticationPrincipal user: CurrentUser,
    ) =
        userService.updateBlocked(id, request.blocked, requestedBy = user.id)

    /** For playing and for the shop. */
    @PostMapping("/{id}/coins")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun giveCoins(
        @PathVariable id: String,
        @Valid @RequestBody request: GiveCoinsRequest,
    ) = userService.giveCoins(id, request.amount)

    @PostMapping("/{id}/reset-password")
    fun resetPassword(
        @PathVariable id: String,
    ) = GeneratedPasswordResponse(userService.resetPassword(id))

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteUser(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) =
        userService.delete(id, requestedBy = user.id)
}
