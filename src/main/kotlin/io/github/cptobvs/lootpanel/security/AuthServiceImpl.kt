package io.github.cptobvs.lootpanel.security

import io.github.cptobvs.lootpanel.accountrequest.AccountRequestRepository
import io.github.cptobvs.lootpanel.accountrequest.AccountRequestType
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.ForbiddenException
import io.github.cptobvs.lootpanel.common.PasswordGenerator
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.common.UnauthorizedException
import io.github.cptobvs.lootpanel.common.visitorNetwork
import io.github.cptobvs.lootpanel.invite.InviteCodeService
import io.github.cptobvs.lootpanel.notification.PushSubscriptionRepository
import io.github.cptobvs.lootpanel.settings.SettingsService
import io.github.cptobvs.lootpanel.user.AccessChanged
import io.github.cptobvs.lootpanel.user.InitialPasswordFile
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRepository
import io.github.cptobvs.lootpanel.user.UserResponse
import io.github.cptobvs.lootpanel.user.add
import io.github.cptobvs.lootpanel.user.rename
import io.github.cptobvs.lootpanel.user.toResponse
import org.springframework.context.ApplicationEventPublisher
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Duration

@Service
class AuthServiceImpl(
    private val users: UserRepository,
    private val inviteCodes: InviteCodeService,
    private val passwordEncoder: PasswordEncoder,
    private val tokens: TokenService,
    private val initialPassword: InitialPasswordFile,
    private val transaction: TransactionTemplate,
    private val clock: Clock,
    private val settings: SettingsService,
    private val pushSubscriptions: PushSubscriptionRepository,
    private val events: ApplicationEventPublisher,
    private val accountRequests: AccountRequestRepository,
) : AuthService {
    private val attempts = SlidingWindow(ATTEMPT_WINDOW, MAX_ATTEMPTS, clock)

    /** Compared for unknown users, so that the response time does not reveal which names exist. */
    private val unknownUserHash = passwordEncoder.encode(PasswordGenerator.generate())

    /** Without a transaction, as hashing takes long and would block a connection. */
    override fun login(username: String, password: String, ipAddress: String): TokenResponse {
        limitAttempts(visitorNetwork(ipAddress))
        val user = users.findByUsername(username)
        val pending = if (user == null) {
            accountRequests.findFirstByTypeAndUsernameIgnoreCase(AccountRequestType.ACCESS, username)
        } else {
            null
        }
        val hash = user?.passwordHash ?: pending?.passwordHash ?: unknownUserHash
        val matches = passwordEncoder.matches(password, hash)
        if (pending != null && matches) throw ForbiddenException("An admin still has to approve your account")
        if (user == null || !matches) throw UnauthorizedException("Invalid username or password")
        if (user.blocked) throw ForbiddenException("This account is blocked")
        return TokenResponse(tokens.createAccessToken(user), user)
    }

    @Transactional
    override fun register(request: RegisterRequest, ipAddress: String): TokenResponse {
        limitAttempts(visitorNetwork(ipAddress))
        val code = inviteCodes.requireValid(request.registrationCode)
        val user = users.add(
            User(request.username, passwordEncoder.encode(request.password)!!, createdAt = clock.instant()),
        )
        code.markAsUsed(user, clock.instant())
        return TokenResponse(tokens.createAccessToken(user), user)
    }

    override fun changePassword(userId: String, request: ChangePasswordRequest): TokenResponse {
        limitAttempts(userId)
        if (!passwordEncoder.matches(request.currentPassword, users.findById(userId).orElseThrow().passwordHash)) {
            throw BadRequestException("Current password is incorrect")
        }
        val newHash = passwordEncoder.encode(request.newPassword)!!
        val user = transaction.execute {
            pushSubscriptions.deleteAll(userId)
            users.findLockedById(userId)!!.apply { changePassword(newHash) }
        }
        initialPassword.deleteIfContains(request.currentPassword)
        events.publishEvent(AccessChanged(userId))
        return TokenResponse(tokens.createAccessToken(user), user)
    }

    @Transactional
    override fun changeUsername(userId: String, username: String): UserResponse {
        limitAttempts(userId)
        return users.rename(users.findLockedById(userId)!!, username).toResponse(settings.get())
    }

    @Transactional(readOnly = true)
    override fun profile(userId: String) = users.findById(userId).orElseThrow().toResponse(settings.get())

    private fun limitAttempts(key: String) {
        if (attempts.add(key) > MAX_ATTEMPTS) {
            throw TooManyRequestsException("Too many attempts. Try again in a minute.")
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 10
        val ATTEMPT_WINDOW: Duration = Duration.ofMinutes(1)
    }
}
