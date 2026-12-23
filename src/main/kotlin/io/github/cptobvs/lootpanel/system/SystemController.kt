package io.github.cptobvs.lootpanel.system

import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Admin")
@RestController
@RequestMapping("/admin/system")
class SystemController(private val system: SystemService) {
    @GetMapping
    fun getSystem() = system.status()

    /** Current CPU and memory usage of all running bots. Docker needs about two seconds to measure it. */
    @GetMapping("/usage")
    fun getUsage() = system.usage()
}
