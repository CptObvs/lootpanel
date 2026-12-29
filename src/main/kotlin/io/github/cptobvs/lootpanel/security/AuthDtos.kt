package io.github.cptobvs.lootpanel.security

import io.github.cptobvs.lootpanel.user.USERNAME_MESSAGE
import io.github.cptobvs.lootpanel.user.USERNAME_PATTERN
import io.github.cptobvs.lootpanel.user.User
import jakarta.validation.Constraint
import jakarta.validation.ConstraintValidator
import jakarta.validation.ConstraintValidatorContext
import jakarta.validation.constraints.Pattern
import kotlin.reflect.KClass

private const val MIN_PASSWORD_LENGTH = 8

/** bcrypt cannot handle more. */
private const val MAX_PASSWORD_BYTES = 72

@Constraint(validatedBy = [NewPasswordValidator::class])
@Target(AnnotationTarget.FIELD)
annotation class NewPassword(
    val message: String = "must have $MIN_PASSWORD_LENGTH to $MAX_PASSWORD_BYTES characters, special ones count twice",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out jakarta.validation.Payload>> = [],
)

class NewPasswordValidator : ConstraintValidator<NewPassword, String> {
    override fun isValid(password: String, context: ConstraintValidatorContext) =
        password.length >= MIN_PASSWORD_LENGTH && password.toByteArray().size <= MAX_PASSWORD_BYTES
}

data class RegisterRequest(
    @field:Pattern(regexp = USERNAME_PATTERN, message = USERNAME_MESSAGE)
    val username: String,
    @field:NewPassword val password: String,
    val registrationCode: String,
)

data class ChangePasswordRequest(
    val currentPassword: String,
    @field:NewPassword val newPassword: String,
)

data class ChangeUsernameRequest(
    @field:Pattern(regexp = USERNAME_PATTERN, message = USERNAME_MESSAGE) val username: String,
)

data class TokenResponse(val accessToken: String, val tokenType: String, val userId: String, val username: String) {
    constructor(token: String, user: User) : this(token, BEARER, user.id, user.username)

    private companion object {
        const val BEARER = "bearer"
    }
}
