package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Bots")
@RestController
@RequestMapping("/instances")
class InstanceController(private val instances: InstanceService) {
    @GetMapping
    fun listInstances(
        @AuthenticationPrincipal user: CurrentUser,
    ) = instances.list(user)

    /** Create a bot. It is not started yet. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createInstance(
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: CreateInstanceRequest,
    ) =
        instances.create(user, request)

    @GetMapping("/{id}")
    fun getInstance(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = instances.get(id, user)

    /** Change some settings. A running bot uses them after a restart. */
    @PatchMapping("/{id}")
    fun updateInstance(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
        @Valid @RequestBody request: UpdateInstanceRequest,
    ) = instances.update(id, user, request)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteInstance(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = instances.delete(id, user)

    /** Answers at once. The result follows as an event, because the image may have to be downloaded first. */
    @PostMapping("/{id}/start")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun startInstance(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = instances.start(id, user)

    @PostMapping("/{id}/stop")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun stopInstance(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = instances.stop(id, user)

    @PostMapping("/{id}/restart")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun restartInstance(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) =
        instances.restart(id, user)

    /** Let a running bot run for the full time again, counted from now. */
    @PostMapping("/{id}/extend")
    fun extendInstance(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = instances.extend(id, user)

    /** Put the bot at the top of its owner's list, instead of the one before. */
    @PutMapping("/{id}/pin")
    fun pinInstance(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: PinRequest,
    ) = instances.pin(id, user, request.pinned)

    /** Open the login page of a store in the bot's browser. The bot itself continues with the next start or restart. */
    @PostMapping("/{id}/login")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun openLogin(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
        @RequestBody request: OpenLoginRequest,
    ) = instances.openLogin(id, user, request.store)

    /** The user has logged in to the store that is open. */
    @PostMapping("/{id}/login/confirm")
    fun confirmLogin(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = instances.confirmLogin(id, user)

    /** Current CPU and memory usage. Docker needs about two seconds to measure it. */
    @GetMapping("/{id}/stats")
    fun getStats(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
    ) = instances.stats(id, user)
}
