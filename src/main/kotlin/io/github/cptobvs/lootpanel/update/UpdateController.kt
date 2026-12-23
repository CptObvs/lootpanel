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
class UpdateController(private val updates: UpdateService, private val installation: InstallationService) {
    @GetMapping
    fun getUpdates() = updates.status()

    @PostMapping("/check")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun checkForUpdates() = updates.startCheck()

    @PostMapping("/restart-bots")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun restartOutdatedBots() = updates.restartOutdatedBots()

    /** State and output of the last or current installation. */
    @GetMapping("/installation")
    fun getInstallation() = installation.status()

    /** Install the newest version of LootPanel. It restarts at the end, the bots keep running. */
    @PostMapping("/installation")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun install() = installation.start()
}
