package io.github.cptobvs.lootpanel.storage

import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Admin")
@RestController
@RequestMapping("/admin/storage")
class StorageController(private val storage: StorageService) {
    @GetMapping
    fun getStorage() = storage.usage()

    /** Delete what bots that do not exist any more have left, and Docker's build cache. */
    @PostMapping("/clean-up")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cleanUpStorage() = storage.cleanUp()
}
