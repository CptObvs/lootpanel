package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/** The accounts of a games bot at the stores where LootPanel claims itself. */
@Tag(name = "Stores")
@RestController
@RequestMapping("/instances/{id}/stores/{store}")
class StoreController(private val stores: StoreService) {
    /** The store's own login page, for the browser of the user. */
    @PostMapping("/login")
    fun startStoreLogin(
        @PathVariable id: String,
        @PathVariable store: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = stores.startLogin(id, user, store)

    /** Only for logins with a redirect: the browser then shows an empty page, whose address finishes the login. */
    @PutMapping("/login")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun finishStoreLogin(
        @PathVariable id: String,
        @PathVariable store: String,
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: StoreLoginRequest,
    ) = stores.finishLogin(id, user, store, request.address)

    /** Asked again and again while the user confirms the login at the store. */
    @PostMapping("/login/check")
    fun checkStoreLogin(
        @PathVariable id: String,
        @PathVariable store: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = stores.checkLogin(id, user, store)

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun disconnectStore(
        @PathVariable id: String,
        @PathVariable store: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = stores.disconnect(id, user, store)
}
