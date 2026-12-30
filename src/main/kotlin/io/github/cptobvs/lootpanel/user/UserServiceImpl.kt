package io.github.cptobvs.lootpanel.user

import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NotFoundException
import io.github.cptobvs.lootpanel.common.PasswordGenerator
import io.github.cptobvs.lootpanel.instance.InstanceService
import io.github.cptobvs.lootpanel.notification.PushSubscriptionRepository
import io.github.cptobvs.lootpanel.settings.SettingsService
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock

@Service
class UserServiceImpl(
    private val users: UserRepository,
    private val instances: InstanceService,
    private val passwordEncoder: PasswordEncoder,
    private val transaction: TransactionTemplate,
    private val settings: SettingsService,
    private val clock: Clock,
    private val pushSubscriptions: PushSubscriptionRepository,
    private val events: ApplicationEventPublisher,
    private val coins: Coins,
) : UserService {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    override fun list(): List<UserResponse> {
        val settings = settings.get()
        return users.findAllByOrderByCreatedAt().map { it.toResponse(settings) }
    }

    @Transactional
    override fun create(username: String): String {
        val password = PasswordGenerator.generate()
        users.add(User(username, passwordEncoder.encode(password)!!, createdAt = clock.instant()))
        return password
    }

    @Transactional
    override fun updateRole(userId: String, role: UserRole): UserResponse {
        if (role != UserRole.ADMIN) requireOtherAdmin(userId)
        events.publishEvent(AccessChanged(userId))
        return change(userId) { it.role = role }
    }

    @Transactional
    override fun updateLimits(userId: String, limits: UpdateLimitsRequest) = change(userId) {
        it.maxInviteCodes = limits.maxInviteCodes
        it.maxBots = limits.maxBots
    }

    override fun updateBlocked(userId: String, blocked: Boolean, requestedBy: String): UserResponse {
        if (blocked && userId == requestedBy) throw ConflictException("You cannot block your own account")
        val user = transaction.execute {
            if (blocked) requireOtherAdmin(userId)
            change(userId) { it.blocked = blocked }
        }
        if (blocked) {
            events.publishEvent(AccessChanged(userId))
            instances.stopAllOf(userId)
        }
        return user
    }

    @Transactional
    override fun giveCoins(userId: String, amount: Long) {
        if (!users.existsById(userId)) throw NotFoundException("User not found")
        coins.add(userId, CoinSource.GIFT, amount)
        logger.info("Gave {} coins to user {}", amount, userId)
    }

    @Transactional
    override fun resetPassword(userId: String): String {
        val password = PasswordGenerator.generate()
        change(userId) { it.changePassword(passwordEncoder.encode(password)!!) }
        pushSubscriptions.deleteAll(userId)
        events.publishEvent(AccessChanged(userId))
        return password
    }

    override fun delete(userId: String, requestedBy: String) {
        if (userId == requestedBy) throw ConflictException("You cannot delete your own account")
        if (!users.existsById(userId)) throw NotFoundException("User not found")
        transaction.executeWithoutResult { requireOtherAdmin(userId) }
        // Not in one transaction: stopping containers takes too long to block the database.
        instances.deleteAllOf(userId)
        users.deleteById(userId)
        events.publishEvent(AccessChanged(userId))
        logger.info("Deleted user {}", userId)
    }

    private fun change(userId: String, change: (User) -> Unit): UserResponse {
        val user = users.findLockedById(userId) ?: throw NotFoundException("User not found")
        return user.also(change).toResponse(settings.get())
    }

    /** Locks all admins, so that two of them cannot demote each other at the same time. */
    private fun requireOtherAdmin(userId: String) {
        val (others, same) = users.findLockedByRoleOrderById(UserRole.ADMIN).partition { it.id != userId }
        if (same.isNotEmpty() && others.none { !it.blocked }) throw ConflictException("This is the last admin")
    }
}
