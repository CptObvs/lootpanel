package io.github.cptobvs.lootpanel.accountrequest

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.BaseEntity
import io.github.cptobvs.lootpanel.common.NamedValue
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import java.time.Instant

enum class AccountRequestType(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** Someone without an invite code would like to have an account. */
    ACCESS("access"),

    /** A user has forgotten the password. */
    PASSWORD("password"),
}

/**
 * Asks the admins for something without a login.
 *
 * @property passwordHash of the future user, only for [AccountRequestType.ACCESS]
 * @property userId whose password it is, only for [AccountRequestType.PASSWORD]
 * @property note who it is or how to reach them, unchecked
 */
@Entity
@Table(name = "account_requests")
class AccountRequest(
    @Enumerated(EnumType.STRING) var type: AccountRequestType,
    var username: String,
    var passwordHash: String? = null,
    var userId: String? = null,
    var note: String,
    var createdAt: Instant,
) : BaseEntity()
