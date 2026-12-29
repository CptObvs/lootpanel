package io.github.cptobvs.lootpanel.accountrequest

import io.github.cptobvs.lootpanel.security.NewPassword
import io.github.cptobvs.lootpanel.user.USERNAME_MESSAGE
import io.github.cptobvs.lootpanel.user.USERNAME_PATTERN
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.time.Instant

private const val MAX_NOTE_LENGTH = 300

/** @property note who it is, for the admins */
data class AccessRequest(
    @field:Pattern(regexp = USERNAME_PATTERN, message = USERNAME_MESSAGE) val username: String,
    @field:NewPassword val password: String,
    @field:NotBlank
    @field:Size(max = MAX_NOTE_LENGTH)
    val note: String,
)

/** @property note where the admins can send the new password */
data class PasswordRequest(
    @field:Pattern(regexp = USERNAME_PATTERN, message = USERNAME_MESSAGE) val username: String,
    @field:NotBlank
    @field:Size(max = MAX_NOTE_LENGTH)
    val note: String,
)

data class AccountRequestResponse(
    val id: String,
    val type: AccountRequestType,
    val username: String,
    val note: String,
    val createdAt: Instant,
)

/** @property password the new one after a forgotten password. It cannot be shown again. */
data class ApprovalResponse(val password: String?)
