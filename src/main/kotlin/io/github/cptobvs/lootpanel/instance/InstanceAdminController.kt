package io.github.cptobvs.lootpanel.instance

import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Admin")
@RestController
@RequestMapping("/admin/bots")
@ResponseStatus(HttpStatus.ACCEPTED)
class InstanceAdminController(private val instances: InstanceService) {
    /** Start all stopped bots, except those of blocked users. */
    @PostMapping("/start")
    fun startAll() = instances.startAll()

    @PostMapping("/stop")
    fun stopAll() = instances.stopAll()

    @PostMapping("/restart")
    fun restartAll() = instances.restartAll()
}
