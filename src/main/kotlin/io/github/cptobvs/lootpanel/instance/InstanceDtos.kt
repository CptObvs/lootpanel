package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.bot.GameStore
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.time.Instant

private const val TWITCH_NAME = "[A-Za-z0-9_]{1,25}"
private const val TWITCH_NAME_MESSAGE = "is not a valid Twitch name"
private const val MAX_NAME_LENGTH = 40
private const val MAX_GAMES = 5000
private const val MAX_GAME_LENGTH = 100

/** Older accounts may use their e-mail address. */
private const val STEAM_NAME = "[A-Za-z0-9_.@+-]{2,64}"
private const val NAME_MESSAGE = "must have at most {max} characters"
private const val NO_STORES_MESSAGE = "needs at least one store"

data class CreateInstanceRequest(
    val minerType: String,
    @field:Size(max = MAX_NAME_LENGTH, message = NAME_MESSAGE) val name: String? = null,
    @field:Pattern(regexp = TWITCH_NAME, message = TWITCH_NAME_MESSAGE) val twitchUsername: String? = null,
    @field:Schema(requiredMode = RequiredMode.NOT_REQUIRED)
    val streamers: List<
        @Pattern(regexp = TWITCH_NAME, message = TWITCH_NAME_MESSAGE)
        String,
    > = emptyList(),
    @field:Schema(requiredMode = RequiredMode.NOT_REQUIRED)
    @field:Size(min = 1, message = NO_STORES_MESSAGE)
    val stores: List<GameStore> = GameStore.DEFAULT,
    /** Name for logging in, not the one that friends see. */
    @field:Pattern(regexp = STEAM_NAME, message = "is not a valid Steam account name") val steamLogin: String? = null,
)

/** Missing values stay as they are. */
data class UpdateInstanceRequest(
    @field:Size(max = MAX_NAME_LENGTH, message = NAME_MESSAGE) val name: String? = null,
    val streamers: List<
        @Pattern(regexp = TWITCH_NAME, message = TWITCH_NAME_MESSAGE)
        String,
    >? = null,
    @field:Size(min = 1, message = NO_STORES_MESSAGE) val stores: List<GameStore>? = null,
    @field:Size(max = MAX_GAMES, message = "must have at most {max} entries")
    val games: List<
        @NotBlank(message = "must not be blank")
        @Size(max = MAX_GAME_LENGTH, message = NAME_MESSAGE)
        String,
    >? = null,
    val skipGames: Boolean? = null,
    val dropsOrder: DropsOrder? = null,
    val dropsOnly: Boolean? = null,
    @field:Valid val pointsSettings: PointsSettings? = null,
    @field:Valid val claimSettings: ClaimSettings? = null,
    @field:Valid val steamSettings: SteamSettings? = null,
    val kickSettings: KickSettings? = null,
)

data class OpenLoginRequest(val store: GameStore)

data class InstanceResponse(
    val id: String,
    val userId: String,
    val name: String?,
    val minerType: String,
    val status: InstanceStatus,
    val lastError: String?,
    /** The bot is running but has crashed several times in a row. */
    val crashing: Boolean,
    /** Since when a running points miner gets no points, although somebody is live. Null if all is well. */
    val idleSince: Instant?,
    /** The bot has a web interface that can be opened now. */
    val hasWebUi: Boolean,
    val twitchUsername: String?,
    /** Twitch does not know the name, so no login can succeed. */
    val unknownUsername: Boolean,
    val activationCode: String?,
    val activationUrl: String?,
    /** Null for other types of bots, and until a running one has told it. */
    val kickLogin: KickLogin?,
    /** A Twitch drops miner has no login. The user logs it in on its own web interface. */
    val needsLogin: Boolean,
    /** Games that a Twitch drops miner should watch, but whose account is not linked to Twitch. */
    val unlinkedGames: List<String>,
    /** Null as long as a Twitch drops miner has something to collect, and for other types of bots. */
    val dropsOutlook: DropsOutlook?,
    val streamers: List<String>,
    /** Null for other types of bots, as are the settings, and until a running one has told it. */
    val steamState: SteamState?,
    val steamLogin: String?,
    val steamSettings: SteamSettings?,
    /** What a Kick miner collects drops for, or the ids of games for a Steam bot. Empty means everything. */
    val games: List<String>,
    /** The games are those that it leaves out. Null for other types of bots. */
    val skipGames: Boolean?,
    /** Null for bots other than Kick miners. */
    val dropsOrder: DropsOrder?,
    val kickSettings: KickSettings?,
    /** Whether a Kick miner only runs while there are drops for it. Null for other types of bots. */
    val dropsOnly: Boolean?,
    /** The bot is stopped and starts by itself as soon as there are drops for it. */
    val waitsForDrops: Boolean,
    /** When the bot looks again by itself. Null if it is not asleep, or something else wakes it. */
    val wakesAt: Instant?,
    /** When the bot starts again by itself after the error. Null if it does not. */
    val retryAt: Instant?,
    /** Null for other types of bots, as are the settings for claiming. */
    val pointsSettings: PointsSettings?,
    val claimSettings: ClaimSettings?,
    /** How often a bot may look for games at most, null for other types of bots. */
    val shortestIntervalHours: Int?,
    val stores: List<GameStore>,
    /** The store whose login page is open instead of the bot. */
    val loginStore: GameStore?,
    /** Without the stores of which nothing is known. */
    val storeLogins: List<StoreLogin>,
    val restartRequired: Boolean,
    /** The running bot uses an older image than the downloaded one. */
    val updateAvailable: Boolean,
    val createdAt: Instant,
    val lastStartedAt: Instant?,
    val lastStoppedAt: Instant?,
    /** When the bot stops by itself. Null for never. Not later than [lastStoppedAt] if it has done so. */
    val expiresAt: Instant?,
    /** The one bot that its owner wants to see first. */
    val pinned: Boolean,
)

data class PinRequest(val pinned: Boolean)

/** @property count bots that are changing their state now */
data class BulkResponse(val count: Int)

data class InstanceStats(val cpuPercent: Double, val memoryBytes: Long, val memoryLimitBytes: Long)
