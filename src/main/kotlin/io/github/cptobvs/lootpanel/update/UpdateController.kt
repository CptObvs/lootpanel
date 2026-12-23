package io.github.cptobvs.lootpanel.update

import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Admin")
@RestController
@RequestMapping("/admin/updates")
class UpdateController(private val updates: UpdateService) {
    @GetMapping
    fun getUpdates() = updates.status()

    @PostMapping("/check")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun checkForUpdates() = updates.startCheck()

    @PostMapping("/restart-bots")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun restartOutdatedBots() = updates.restartOutdatedBots()
}
