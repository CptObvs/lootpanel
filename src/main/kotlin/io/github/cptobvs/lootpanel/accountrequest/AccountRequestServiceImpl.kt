package io.github.cptobvs.lootpanel.accountrequest

import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.SlidingWindow
import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import io.github.cptobvs.lootpanel.common.visitorNetwork
import io.github.cptobvs.lootpanel.notification.AccessRequested
import io.github.cptobvs.lootpanel.notification.Notification
import io.github.cptobvs.lootpanel.notification.PasswordRequested
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.user.Permission
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRepository
import io.github.cptobvs.lootpanel.user.UserRole
import io.github.cptobvs.lootpanel.user.UserService
import io.github.cptobvs.lootpanel.user.add
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.util.concurrent.TimeUnit

@Service
class AccountRequestServiceImpl(
    private val requests: AccountRequestRepository,
    private val users: UserRepository,
    private val userService: UserService,
    private val passwordEncoder: PasswordEncoder,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : AccountRequestService {
    private val attempts = SlidingWindow(ATTEMPT_WINDOW, clock)

    override fun askForAccess(request: AccessRequest, ipAddress: String) {
        limit(ipAddress, AccountRequestType.ACCESS)
        val isTaken = users.existsByUsernameIgnoreCase(request.username) || pending(request.username) != null
        if (isTaken) throw ConflictException("Username is already taken")
        add(
            AccountRequest(
                type = AccountRequestType.ACCESS,
                username = request.username,
                passwordHash = passwordEncoder.encode(request.password)!!,
                note = request.note.trim(),
                createdAt = clock.instant(),
            ),
            AccessRequested(request.username),
        )
    }

    override fun askForPassword(request: PasswordRequest, ipAddress: String) {
        limit(ipAddress, AccountRequestType.PASSWORD)
        val user = users.findByUsername(request.username)
            ?: users.findByUsernameKey(request.username.lowercase())
            ?: return
        if (requests.countByUserId(user.id) >= MAX_OPEN_PER_USER) return
        add(
            AccountRequest(
                type = AccountRequestType.PASSWORD,
                username = user.username,
                userId = user.id,
                note = request.note.trim(),
                createdAt = clock.instant(),
            ),
            PasswordRequested(user.username),
        )
    }

    override fun list() = requests.findAllByOrderByCreatedAt().map {
        AccountRequestResponse(it.id, it.type, it.username, it.note, it.createdAt)
    }

    @Transactional
    override fun approve(id: String, approvedBy: String): ApprovalResponse {
        val request = requests.findLockedById(id) ?: throw NotFoundException(NOT_FOUND)
        return when (request.type) {
            AccountRequestType.ACCESS -> {
                requests.delete(request)
                users.add(User(request.username, request.passwordHash!!, createdAt = clock.instant()))
                ApprovalResponse(password = null)
            }

            AccountRequestType.PASSWORD -> {
                val userId = request.userId!!
                // It would log out the admin before the password can be read.
                if (userId == approvedBy) throw ConflictException("Another admin has to reset your password")
                // All of them, because the next one would replace the password again.
                val _ = requests.deleteByUserId(userId)
                ApprovalResponse(userService.resetPassword(userId))
            }
        }
    }

    @Transactional
    override fun reject(id: String) =
        requests.delete(requests.findLockedById(id) ?: throw NotFoundException(NOT_FOUND))

    @Scheduled(initialDelay = 0, fixedDelay = 24, timeUnit = TimeUnit.HOURS)
    override fun deleteOld() {
        val _ = requests.deleteBefore(clock.instant() - KEEP)
    }

    private fun pending(username: String) =
        requests.findFirstByTypeAndUsernameIgnoreCase(AccountRequestType.ACCESS, username)

    private fun add(request: AccountRequest, notification: Notification) {
        requests.save(request)
        users.findByRoleIn(UserRole.having(Permission.MANAGE_USERS)).forEach {
            events.publishEvent(UserNotification(it.id, notification))
        }
    }

    /** Anyone on the internet can ask. Whoever floods one type does not block the other. */
    private fun limit(ipAddress: String, type: AccountRequestType) {
        if (attempts.add(visitorNetwork(ipAddress)) > MAX_ATTEMPTS || requests.countByType(type) >= MAX_OPEN) {
            throw TooManyRequestsException("Too many requests. Try again later.")
        }
    }

    private companion object {
        const val NOT_FOUND = "Request not found"
        const val MAX_ATTEMPTS = 10
        const val MAX_OPEN = 50
        const val MAX_OPEN_PER_USER = 3
        val ATTEMPT_WINDOW: Duration = Duration.ofDays(1)
        val KEEP: Duration = Duration.ofDays(30)
    }
}
