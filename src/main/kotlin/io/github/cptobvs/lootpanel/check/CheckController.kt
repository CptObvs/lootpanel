package io.github.cptobvs.lootpanel.check

import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Admin")
@RestController
@RequestMapping("/admin/checks")
class CheckController(private val checks: CheckService) {
    /** Check everything now. Takes a few seconds. */
    @GetMapping
    fun runChecks() = checks.runAll()
}
