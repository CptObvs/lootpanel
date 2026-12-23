package io.github.cptobvs.lootpanel.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import java.time.Duration
import java.time.temporal.ChronoUnit

@Configuration
class TimeConfig {
    /** As precise as the timestamps in the database, so that a stored time equals the original. */
    @Bean
    fun clock(): Clock = Clock.tick(Clock.systemUTC(), PRECISION)

    private companion object {
        val PRECISION: Duration = Duration.of(1, ChronoUnit.MICROS)
    }
}
