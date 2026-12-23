package io.github.cptobvs.lootpanel.invite

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Invite codes")
@RestController
@RequestMapping("/codes")
class InviteCodeController(private val inviteCodes: InviteCodeService) {
    @GetMapping
    fun listCodes(
        @AuthenticationPrincipal user: CurrentUser,
    ) = inviteCodes.list(user)

    @PostMapping("/generate")
    fun generateCode(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: GenerateCodeRequest,
    ) =
        inviteCodes.generate(user, request.expiresInHours)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteCode(
        @AuthenticationPrincipal user: CurrentUser,
        @PathVariable id: String,
    ) = inviteCodes.delete(id, user)
}
