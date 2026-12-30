package io.github.cptobvs.lootpanel.instance

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.BadRequestException
import io.github.cptobvs.lootpanel.common.BaseEntity
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NamedValue
import jakarta.persistence.Column
import jakarta.persistence.Embedded
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import jakarta.persistence.Transient
import java.time.Duration
import java.time.Instant

enum class InstanceStatus(
    @get:JsonValue override val value: String,
) : NamedValue {
    STOPPED("stopped"),
    STARTING("starting"),
    RUNNING("running"),
    STOPPING("stopping"),
}

/** The names are those of Lurkloot. */
enum class DropsOrder(
    @get:JsonValue override val value: String,
) : NamedValue {
    ENDING_SOONEST("ending_soonest"),

    /** Those with the fewest live channels. */
    LOWEST_AVAILABILITY("lowest_availability"),
}

/** A bot of a user. */
@Entity
@Table(name = "miner_instances")
class Instance(
    var userId: String,
    @Column(name = "miner_type") var type: String,
    var name: String?,
    var twitchUsername: String?,
    var streamers: List<String>,
    @Enumerated(EnumType.STRING) var stores: List<GameStore>,
    /** Null for other types of bots, as are the claim settings. */
    @Embedded var pointsSettings: PointsSettings?,
    @Embedded var claimSettings: ClaimSettings?,
    var createdAt: Instant,
) : BaseEntity() {
    /** Name of the account that a Steam bot collects cards for, in lower case. */
    var steamLogin: String? = null

    @Embedded
    var steamSettings: SteamSettings? = null

    /**
     * What a Kick miner collects drops for, the most important first. For a Steam bot the ids of the games
     * whose cards it collects. Empty means everything.
     */
    var games: List<String> = emptyList()

    /** Collect for everything except the games. */
    var skipGames: Boolean = false

    /** Which drops a Kick miner collects first, when the order of the games does not tell. */
    @Enumerated(EnumType.STRING)
    var dropsOrder: DropsOrder = DropsOrder.ENDING_SOONEST

    /** Null for other types of bots. */
    @Embedded
    var kickSettings: KickSettings? = null

    /** Whether a Kick miner only runs while there are drops for it. */
    var dropsOnly: Boolean = true

    /** Stopped until there are drops again. Then it starts by itself. */
    var waitsForDrops: Boolean = false

    /** Stopped by an error. Then it starts again by itself. */
    var retryAt: Instant? = null

    /** How often it has done so since it last ran for a while. */
    var retries: Int = 0

    /** Lets a Kick miner act as its owner, so the API never returns it. Null after a login with the phone. */
    var kickToken: String? = null

    @Enumerated(EnumType.STRING)
    var status: InstanceStatus = InstanceStatus.STOPPED

    /** Port of the web UI on this machine, while the bot is not stopped. */
    var port: Int? = null
    var lastError: String? = null
    var lastStartedAt: Instant? = null
    var lastStoppedAt: Instant? = null
    var settingsChangedAt: Instant? = null

    /** When the bot stops by itself, or has done so. Null for never. */
    var expiresAt: Instant? = null

    /** At the top of the owner's list, one bot at most. */
    var pinned: Boolean = false

    /** The store whose login page is open instead of the bot. */
    @Enumerated(EnumType.STRING)
    var loginStore: GameStore? = null

    /** Where the user has logged in, as far as known. */
    @Enumerated(EnumType.STRING)
    var signedInStores: List<GameStore> = emptyList()

    /** Whether a bot looks for games at once, whatever its settings: on its first start and after a login. */
    @field:Transient
    var mustSearchOnStart: Boolean = true

    /** Whether a Kick miner or a Steam bot collects something for a game. */
    fun wantsGame(game: String?): Boolean =
        games.isEmpty() || games.any { it.equals(game, ignoreCase = true) } != skipGames

    val containerName: String
        get() = containerName(id)

    /** Whether the stopped bot starts again without its owner. */
    val startsByItself: Boolean
        get() = status == InstanceStatus.STOPPED && (waitsForDrops || retryAt != null)

    /** Whether the bot only runs when there is something to get. */
    val savesPower: Boolean
        get() = when (type) {
            BotType.KICK_DROPS -> dropsOnly
            BotType.TWITCH_POINTS -> pointsSettings?.liveOnly == true && streamers.isNotEmpty()
            else -> false
        }

    /** Whether the running container still uses older settings. */
    val restartRequired: Boolean
        get() {
            val startedAt = lastStartedAt ?: return false
            return status != InstanceStatus.STOPPED && settingsChangedAt?.isAfter(startedAt) == true
        }

    fun markAsStarting(now: Instant, port: Int?, loginStore: GameStore? = null) {
        mustSearchOnStart = lastStartedAt == null || this.loginStore != null
        status = InstanceStatus.STARTING
        this.port = port
        this.loginStore = loginStore
        lastError = null
        retryAt = null
        lastStartedAt = now
    }

    /** @param mayRetry whether the bot shall start again after the error */
    fun markAsStopped(
        now: Instant,
        error: String? = null,
        waitsForDrops: Boolean = false,
        mayRetry: Boolean = false,
    ) {
        // Whoever opened a login page is there to see that it failed.
        retryAt = if (mayRetry && !waitsForDrops && loginStore == null) nextRetry(now) else null
        status = InstanceStatus.STOPPED
        port = null
        loginStore = null
        lastError = error
        lastStoppedAt = now
        this.waitsForDrops = waitsForDrops
    }

    /** Waits longer each time, and gives up in the end. */
    private fun nextRetry(now: Instant): Instant? {
        if (lastStartedAt?.isBefore(now - STABLE_AFTER) == true) retries = 0
        val time = RETRY_DELAYS.getOrNull(retries)?.let { now + it } ?: return null
        if (expiresAt?.isBefore(time) == true) return null
        retries++
        return time
    }

    fun requireRunning() {
        if (status != InstanceStatus.RUNNING) throw ConflictException("The bot is not running")
    }

    fun requireType(expected: String) {
        if (type != expected) throw BadRequestException("Only available for bots of type $expected")
    }

    companion object {
        const val CONTAINER_PREFIX = "miner-"

        /** Long enough together to outlast a failure of the internet connection or of a site. */
        val RETRY_DELAYS: List<Duration> = listOf(1L, 5L, 15L, 60L, 180L).map(Duration::ofMinutes)

        /** Longer than the monitor needs to notice an endless loop of crashes. */
        val STABLE_AFTER: Duration = Duration.ofHours(1)

        private val ID = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

        fun containerName(instanceId: String) = "$CONTAINER_PREFIX$instanceId"

        /** The bot of a container, null for containers that only have a similar name. */
        fun idOf(containerName: String): String? =
            containerName.removePrefix(CONTAINER_PREFIX).takeIf { it != containerName && isId(it) }

        fun isId(text: String) = ID.matches(text)
    }
}
