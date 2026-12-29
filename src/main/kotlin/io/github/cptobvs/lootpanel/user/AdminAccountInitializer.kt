package io.github.cptobvs.lootpanel.user

import io.github.cptobvs.lootpanel.common.PasswordGenerator
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.notification.PushSubscriptionRepository
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

/** Creates the first admin and resets a forgotten password if configured. */
@Component
class AdminAccountInitializer(
    private val users: UserRepository,
    private val passwordEncoder: PasswordEncoder,
    private val passwordFile: InitialPasswordFile,
    private val clock: Clock,
    private val properties: AppProperties,
    private val pushSubscriptions: PushSubscriptionRepository,
) : ApplicationRunner {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional
    override fun run(args: ApplicationArguments) {
        if (users.count() == 0L) createAdmin()
        val username = properties.resetPasswordFor
        if (username.isNotEmpty()) resetPassword(username)
    }

    private fun createAdmin() {
        val password = PasswordGenerator.generate()
        users.save(User(ADMIN_USERNAME, passwordEncoder.encode(password)!!, UserRole.ADMIN, clock.instant()))
        passwordFile.store(password)
        logger.info("Created user '{}', the password is in {}", ADMIN_USERNAME, passwordFile.path)
    }

    private fun resetPassword(username: String) {
        val user = users.findByUsername(username)
        if (user == null) {
            logger.warn("Cannot reset the password: there is no user '{}'", username)
            return
        }
        val password = PasswordGenerator.generate()
        user.changePassword(passwordEncoder.encode(password)!!)
        pushSubscriptions.deleteAll(user.id)
        passwordFile.store(password)
        logger.info("Reset the password of '{}', the new one is in {}", username, passwordFile.path)
    }

    private companion object {
        const val ADMIN_USERNAME = "admin"
    }
}
