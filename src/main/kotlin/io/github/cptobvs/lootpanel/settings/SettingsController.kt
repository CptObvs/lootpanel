package io.github.cptobvs.lootpanel.settings

import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Admin")
@RestController
@RequestMapping("/admin/settings")
class SettingsController(private val settings: SettingsService) {
    @GetMapping
    fun getSettings() = settings.get()

    /** Bots use new memory limits and intervals from their next start. */
    @PutMapping
    fun updateSettings(
        @Valid @RequestBody request: SettingsDto,
    ) = settings.update(request)
}
