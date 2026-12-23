package io.github.cptobvs.lootpanel.console

import io.github.cptobvs.lootpanel.common.EventStreamResponse
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.user.CurrentUser
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletResponse
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

private const val DEFAULT_LINES = "200"
private const val MAX_LINES = 5000L

@Tag(name = "Console")
@RestController
@RequestMapping("/instances/{id}/logs")
class ConsoleController(private val instances: InstanceService, private val console: ConsoleService) {
    /** Server-Sent Events: recent lines first, then live output. Ends with an `end` event. */
    @EventStreamResponse
    @GetMapping
    fun streamLogs(
        @PathVariable id: String,
        @RequestParam(defaultValue = DEFAULT_LINES) @Min(1) @Max(MAX_LINES) tail: Int,
        @AuthenticationPrincipal user: CurrentUser,
        response: HttpServletResponse,
    ) = console.stream(instances.require(id, user), tail).writeTo(response)

    /** The complete stored output as a text file. */
    @GetMapping("/download", produces = [MediaType.TEXT_PLAIN_VALUE])
    fun downloadLogs(
        @PathVariable id: String,
        @AuthenticationPrincipal user: CurrentUser,
        response: HttpServletResponse,
    ) {
        val instance = instances.require(id, user)
        val attachment = ContentDisposition.attachment().filename("$id.log").build()
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, attachment.toString())
        response.contentType = MediaType(MediaType.TEXT_PLAIN, Charsets.UTF_8).toString()
        console.export(instance, response.writer)
    }
}
