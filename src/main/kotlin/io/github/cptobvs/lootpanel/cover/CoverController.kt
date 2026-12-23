package io.github.cptobvs.lootpanel.cover

import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.CacheControl
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Duration

/** Public, because browsers load pictures without the token. The ids cannot be guessed. */
@Tag(name = "Results")
@RestController
@RequestMapping("/covers")
class CoverController(private val covers: CoverService) {
    @SecurityRequirements
    @GetMapping("/{id}")
    fun getCover(
        @PathVariable id: String,
    ): ResponseEntity<ByteArray> {
        val cover = covers.find(id) ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok()
            .contentType(cover.type.mediaType)
            .cacheControl(CacheControl.maxAge(MAX_AGE).cachePrivate())
            .body(cover.content)
    }

    private companion object {
        val MAX_AGE: Duration = Duration.ofDays(30)
    }
}
