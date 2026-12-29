package io.github.cptobvs.lootpanel.accountrequest

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Account requests")
@RestController
class AccountRequestController(private val requests: AccountRequestService) {
    /** Ask for an account without an invite code. The login works as soon as an admin has approved it. */
    @SecurityRequirements
    @PostMapping("/auth/request-access")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun requestAccess(
        @Valid @RequestBody body: AccessRequest,
        request: HttpServletRequest,
    ) = requests.askForAccess(body, request.remoteAddr)

    /** Ask the admins for a new password. The answer is the same if there is no such user. */
    @SecurityRequirements
    @PostMapping("/auth/request-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun requestPassword(
        @Valid @RequestBody body: PasswordRequest,
        request: HttpServletRequest,
    ) = requests.askForPassword(body, request.remoteAddr)

    @GetMapping("/admin/users/requests")
    fun listAccountRequests() = requests.list()

    /** Create the user, or set a new password for them and return it. */
    @PostMapping("/admin/users/requests/{id}/approve")
    fun approveAccountRequest(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = requests.approve(id, approvedBy = user.id)

    @DeleteMapping("/admin/users/requests/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun rejectAccountRequest(
        @PathVariable id: String,
    ) = requests.reject(id)
}
