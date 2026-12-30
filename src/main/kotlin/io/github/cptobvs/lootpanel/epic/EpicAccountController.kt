package io.github.cptobvs.lootpanel.epic

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/** Only for the own account, also for admins. */
@Tag(name = "Epic")
@RestController
@RequestMapping("/epic/account")
class EpicAccountController(private val epic: EpicAccountService) {
    @GetMapping
    fun getEpicAccount(
        @AuthenticationPrincipal user: CurrentUser,
    ) = epic.account(user.id)

    /** Epic's own login page, for the browser of the user. */
    @PostMapping("/login")
    fun startEpicLogin(
        @AuthenticationPrincipal user: CurrentUser,
    ) = epic.startLogin(user.id)

    /** After the login the browser shows a page that does not load. Its address finishes the login. */
    @PutMapping("/login")
    fun finishEpicLogin(
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: EpicLoginRequest,
    ) = epic.finishLogin(user.id, request.address)

    /** Look for new games now. Runs in the background. */
    @PostMapping("/check")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun checkEpicAccount(
        @AuthenticationPrincipal user: CurrentUser,
    ) = epic.check(user.id)

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun disconnectEpicAccount(
        @AuthenticationPrincipal user: CurrentUser,
    ) = epic.disconnect(user.id)
}
