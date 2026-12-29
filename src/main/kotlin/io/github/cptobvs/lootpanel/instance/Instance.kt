package io.github.cptobvs.lootpanel.instance

import com.fasterxml.jackson.annotation.JsonValue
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
import java.time.Instant

enum class InstanceStatus(
    @get:JsonValue override val value: String,
) : NamedValue {
    STOPPED("stopped"),
    STARTING("starting"),
    RUNNING("running"),
    STOPPING("stopping"),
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
    /** What a Kick miner collects drops for, the most important first. Empty means everything. */
    var games: List<String> = emptyList()

    /** Whether a Kick miner only runs while there are drops for it. */
    var dropsOnly: Boolean = true

    /** Stopped until there are drops again. Then it starts by itself. */
    var waitsForDrops: Boolean = false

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

    /** The store whose login page is open instead of the bot. */
    @Enumerated(EnumType.STRING)
    var loginStore: GameStore? = null

    /** Where the user has logged in, as far as known. */
    @Enumerated(EnumType.STRING)
    var signedInStores: List<GameStore> = emptyList()

    /** Whether a bot looks for games at once, whatever its settings: on its first start and after a login. */
    @field:Transient
    var mustSearchOnStart: Boolean = true

    val containerName: String
        get() = containerName(id)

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
        lastStartedAt = now
    }

    fun markAsStopped(now: Instant, error: String? = null, waitsForDrops: Boolean = false) {
        status = InstanceStatus.STOPPED
        port = null
        loginStore = null
        lastError = error
        lastStoppedAt = now
        this.waitsForDrops = waitsForDrops
    }

    fun requireRunning() {
        if (status != InstanceStatus.RUNNING) throw ConflictException("The bot is not running")
    }

    fun requireType(expected: String) {
        if (type != expected) throw BadRequestException("Only available for bots of type $expected")
    }

    companion object {
        const val CONTAINER_PREFIX = "miner-"

        private val ID = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

        fun containerName(instanceId: String) = "$CONTAINER_PREFIX$instanceId"

        /** The bot of a container, null for containers that only have a similar name. */
        fun idOf(containerName: String): String? =
            containerName.removePrefix(CONTAINER_PREFIX).takeIf { it != containerName && isId(it) }

        fun isId(text: String) = ID.matches(text)
    }
}
