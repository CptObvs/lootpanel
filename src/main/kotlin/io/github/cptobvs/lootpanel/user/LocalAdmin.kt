package io.github.cptobvs.lootpanel.user

import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import java.time.Clock

/** A login that is always the same, for trying things out with `./gradlew bootRun --args=--spring.profiles.active=local`. */
@Component
@Profile("local")
@Order(Ordered.HIGHEST_PRECEDENCE)
class LocalAdmin(
    private val users: UserRepository,
    private val passwordEncoder: PasswordEncoder,
    private val clock: Clock,
) : ApplicationRunner {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun run(args: ApplicationArguments) {
        users.save(User(NAME, passwordEncoder.encode(NAME)!!, UserRole.ADMIN, clock.instant()))
        logger.info("Log in with '{}' and the password '{}'. Everything is forgotten at the end.", NAME, NAME)
    }

    private companion object {
        const val NAME = "admin"
    }
}
