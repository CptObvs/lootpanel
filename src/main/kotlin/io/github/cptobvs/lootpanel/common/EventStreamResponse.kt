package io.github.cptobvs.lootpanel.common

import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import org.springframework.http.MediaType

/** Documents an endpoint that writes an [EventStream]. */
@ApiResponse(
    responseCode = "200",
    content = [Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE, schema = Schema(type = "string"))],
)
@Target(AnnotationTarget.FUNCTION)
annotation class EventStreamResponse
