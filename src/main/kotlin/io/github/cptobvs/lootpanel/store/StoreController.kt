package io.github.cptobvs.lootpanel.store

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/** Only for the own accounts, also for admins. */
@Tag(name = "Stores")
@RestController
@RequestMapping("/stores")
class StoreController(private val stores: StoreService) {
    /** What the stores give away right now, and the accounts for which LootPanel claims it. */
    @GetMapping
    fun getStores(
        @AuthenticationPrincipal user: CurrentUser,
    ) = stores.all(user.id)

    /** The store's own login page, for the browser of the user. */
    @PostMapping("/{store}/login")
    fun startStoreLogin(
        @AuthenticationPrincipal user: CurrentUser,
        @PathVariable store: String,
    ) = stores.startLogin(user.id, store)

    /** Only for logins with a redirect: the browser then shows an empty page, whose address finishes the login. */
    @PutMapping("/{store}/login")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun finishStoreLogin(
        @AuthenticationPrincipal user: CurrentUser,
        @PathVariable store: String,
        @RequestBody request: StoreLoginRequest,
    ) = stores.finishLogin(user.id, store, request.address)

    /** Asked again and again while the user confirms the login at the store. */
    @PostMapping("/{store}/login/check")
    fun checkStoreLogin(
        @AuthenticationPrincipal user: CurrentUser,
        @PathVariable store: String,
    ) = stores.checkLogin(user.id, store)

    @PutMapping("/{store}/options")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun setStoreOptions(
        @AuthenticationPrincipal user: CurrentUser,
        @PathVariable store: String,
        @RequestBody options: StoreOptions,
    ) = stores.setOptions(user.id, store, options)

    /** Look for new games now. Runs in the background. */
    @PostMapping("/{store}/check")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun checkStore(
        @AuthenticationPrincipal user: CurrentUser,
        @PathVariable store: String,
    ) = stores.check(user.id, store)

    @DeleteMapping("/{store}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun disconnectStore(
        @AuthenticationPrincipal user: CurrentUser,
        @PathVariable store: String,
    ) = stores.disconnect(user.id, store)
}
