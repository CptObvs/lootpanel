package io.github.cptobvs.lootpanel.config

import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.util.unit.DataSize
import org.springframework.validation.annotation.Validated
import java.nio.file.Path
import java.time.Duration
import java.time.ZoneId

@Validated
@ConfigurationProperties("app")
data class AppProperties(
    val dataDir: Path,
    val resetPasswordFor: String,
    /** Empty to use Docker directly. */
    val guardSocket: String,
    val security: Security,
    val bots: Bots,
    @field:Valid val ipGuard: IpGuard,
    val database: Database,
) {
    val instancesDir: Path = dataDir.toAbsolutePath().normalize().resolve("instances")

    /** For the programs that save and restore the database. */
    data class Database(val host: String, val port: Int, val name: String, val username: String, val password: String)

    data class Security(val jwtSecret: String, val tokenLifetime: Duration)

    data class Bots(
        val timezone: ZoneId,
        val logMaxSize: DataSize,
        val firstPort: Int,
        val stopTimeout: Duration,
        val pullOnStart: Boolean,
        val pullTimeout: Duration,
        val images: Images,
        /** Every bot gets a small network from this range. */
        val subnets: String,
    )

    data class Images(
        val twitchDrops: String,
        val kickDrops: String,
        val twitchPoints: String,
        val lightPoints: String,
        val games: String,
        val steam: String,
    )

    data class IpGuard(
        @field:Min(1) val unknownPathLimit: Int,
        val window: Duration,
        val banDuration: Duration,
    )
}
