package io.github.cptobvs.lootpanel.common

import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/** Answers from filters, which run before Spring's exception handling. */
@Component
class ProblemWriter(private val json: JsonMapper) {
    fun write(response: HttpServletResponse, status: HttpStatus, detail: String) {
        response.status = status.value()
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        json.writeValue(response.outputStream, ProblemDetail.forStatusAndDetail(status, detail))
    }
}
