package io.github.cptobvs.lootpanel.common

import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import tools.jackson.databind.DatabindException

/** Turns validation errors into a readable `detail`. */
@RestControllerAdvice
class ApiExceptionHandler : ResponseEntityExceptionHandler() {
    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val messages = ex.fieldErrors.map { "${it.field.toSnakeCase()}: ${it.defaultMessage}" } +
            ex.globalErrors.mapNotNull { it.defaultMessage }
        return respond(ex, messages.distinct().joinToString(), headers, status, request)
    }

    override fun handleHttpMessageNotReadable(
        ex: HttpMessageNotReadableException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val field = (ex.cause as? DatabindException)?.path.orEmpty().mapNotNull { it.propertyName }.joinToString(".")
        val message = if (field.isEmpty()) "Invalid request body" else "$field: missing or invalid value"
        return respond(ex, message, headers, status, request)
    }

    private fun respond(
        ex: Exception,
        detail: String,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ) = handleExceptionInternal(ex, ProblemDetail.forStatusAndDetail(status, detail), headers, status, request)

    private fun String.toSnakeCase() = replace(Regex("(?<=[a-z])[A-Z]")) { "_${it.value.lowercase()}" }
}
