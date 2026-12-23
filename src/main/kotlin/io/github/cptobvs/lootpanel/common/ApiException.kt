package io.github.cptobvs.lootpanel.common

import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

/** Errors whose message is meant for the user. Spring answers them with problem JSON. */
sealed class ApiException(status: HttpStatus, message: String) : ResponseStatusException(status, message)

class BadRequestException(message: String) : ApiException(HttpStatus.BAD_REQUEST, message)

class UnauthorizedException(message: String) : ApiException(HttpStatus.UNAUTHORIZED, message)

class ForbiddenException(message: String) : ApiException(HttpStatus.FORBIDDEN, message)

class NotFoundException(message: String) : ApiException(HttpStatus.NOT_FOUND, message)

class ConflictException(message: String) : ApiException(HttpStatus.CONFLICT, message)

class TooManyRequestsException(message: String) : ApiException(HttpStatus.TOO_MANY_REQUESTS, message)

class BadGatewayException(message: String) : ApiException(HttpStatus.BAD_GATEWAY, message)

class GatewayTimeoutException(message: String) : ApiException(HttpStatus.GATEWAY_TIMEOUT, message)
