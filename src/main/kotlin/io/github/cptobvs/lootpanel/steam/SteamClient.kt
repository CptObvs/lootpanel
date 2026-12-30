package io.github.cptobvs.lootpanel.steam

import io.github.cptobvs.lootpanel.bot.BotKeys
import io.github.cptobvs.lootpanel.bot.SteamBot
import io.github.cptobvs.lootpanel.bot.text
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.SteamState
import io.github.cptobvs.lootpanel.proxy.BotUiClient
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpRequest.BodyPublishers
import java.time.Clock
import java.time.Duration

/** A game whose cards the bot is going to collect. */
data class GameToFarm(val appId: Long, val name: String, val cardsLeft: Int)

/** @property state null while it is unknown, e.g. while the bot connects to Steam */
data class SteamReport(val state: SteamState?, val games: List<GameToFarm>)

/** The API of ArchiSteamFarm. */
@Component
class SteamClient(
    private val http: BotUiClient,
    private val keys: BotKeys,
    private val json: JsonMapper,
    private val clock: Clock,
) {
    fun read(instance: Instance): SteamReport {
        val bot = call(instance, HttpMethod.GET, BOT).path("Result").path(SteamBot.ACCOUNT)
        val farmer = bot.path("CardsFarmer")
        val games = farmer.path("GamesToFarm").take(MAX_GAMES).mapNotNull(::toGame)
        return SteamReport(stateOf(instance, bot, farmer, games), games)
    }

    /** The answer only says that the bot tries. It ignores this while it is already connecting. */
    fun startLogin(instance: Instance) {
        call(instance, HttpMethod.POST, "$BOT/Input", mapOf("Type" to QR_CODE_LOGIN, "Value" to "Y"))
        call(instance, HttpMethod.POST, "$BOT/Start")
    }

    /** Until the owner resumes it, or until the next start. */
    fun pause(instance: Instance) {
        call(instance, HttpMethod.POST, "$BOT/Pause", mapOf("Permanent" to true), PATIENCE)
    }

    fun resume(instance: Instance) {
        call(instance, HttpMethod.POST, "$BOT/Resume", timeout = PATIENCE)
    }

    /** Works without a restart. Returns whether something changed. */
    fun skipOnly(instance: Instance, appIds: Set<Long>): Boolean {
        val skipped = NUMBER.findAll(command(instance, "fb")).mapNotNull { it.value.toLongOrNull() }.toSet()
        val added = appIds - skipped
        val removed = skipped - appIds
        if (added.isNotEmpty()) command(instance, "fbadd", added.joinToString(","))
        if (removed.isNotEmpty()) command(instance, "fbrm", removed.joinToString(","))
        return added.isNotEmpty() || removed.isNotEmpty()
    }

    /** Make the bot look for games with cards again instead of working through the list it has. */
    fun searchAgain(instance: Instance) {
        command(instance, "farm")
    }

    /** Returns what Steam says to it, for example `OK/NoDetail`. */
    fun addToLibrary(instance: Instance, packageId: Long): String =
        command(instance, "addlicense", "sub/$packageId", LICENSE_TIMEOUT)
            .substringAfterLast("Status: ").trim().take(MAX_NAME_LENGTH)

    private fun command(
        instance: Instance,
        name: String,
        arguments: String = "",
        timeout: Duration = TIMEOUT,
    ): String {
        val command = "$name ${SteamBot.ACCOUNT} $arguments".trim()
        return call(
            instance,
            HttpMethod.POST,
            "/Command",
            mapOf("Command" to command),
            timeout,
        ).text("Result").orEmpty()
    }

    private fun stateOf(instance: Instance, bot: JsonNode, farmer: JsonNode, games: List<GameToFarm>): SteamState? {
        // The address comes from the bot, so it must not lead anywhere else.
        val qrUrl = bot.text("QrChallengeURL")?.takeIf { it.startsWith(LOGIN_PAGE) }
        return when {
            bot.isTrue("IsConnectedAndLoggedOn") -> SteamState(
                signedIn = true,
                farming = farmer.path("CurrentGamesFarming").take(MAX_GAMES).mapNotNull(::toGame)
                    .map(GameToFarm::name),
                paused = farmer.isTrue("Paused"),
                accountInUse = !bot.isTrue("IsPlayingPossible"),
                cardsLeft = games.sumOf(GameToFarm::cardsLeft),
                hoursLeft = hours(farmer.text("TimeRemaining")),
            )

            qrUrl != null -> SteamState(signedIn = false, qrUrl)

            bot.isTrue("KeepRunning") -> null

            // Right after the start it has not tried yet.
            bot.path("RequiredInput").asInt(0) == 0 && isNew(instance) -> null

            else -> SteamState(signedIn = false)
        }
    }

    private fun isNew(instance: Instance) = instance.lastStartedAt?.isAfter(clock.instant() - STARTUP_TIME) == true

    private fun toGame(game: JsonNode): GameToFarm? {
        val appId = game.path("AppID").asLong(0)
        // The database does not take the character 0.
        val name = game.text("GameName")?.replace("\u0000", "")?.take(MAX_NAME_LENGTH)
        if (appId <= 0 || name == null) return null
        return GameToFarm(appId, name, game.path("CardsRemaining").asInt(0).coerceIn(0, MAX_CARDS))
    }

    /** Rounded up. The format is `1.02:30:00.5`, where the days and the fraction may be missing. */
    private fun hours(time: String?): Int {
        val (days, hours, minutes) = TIME.matchEntire(time.orEmpty())?.destructured ?: return 0
        val rest = if (minutes.toInt() > 0) 1 else 0
        return (days.toIntOrNull() ?: 0) * HOURS_PER_DAY + hours.toInt() + rest
    }

    private fun JsonNode.isTrue(name: String) = path(name).asBoolean(false)

    private fun call(
        instance: Instance,
        method: HttpMethod,
        path: String,
        content: Any? = null,
        timeout: Duration = TIMEOUT,
    ): JsonNode {
        val port = instance.port ?: throw ConflictException("The bot is not running")
        val headers = HttpHeaders().apply {
            set("Authentication", keys.keyFor(instance.id))
            contentType = MediaType.APPLICATION_JSON
        }
        val body = content?.let { BodyPublishers.ofString(json.writeValueAsString(it)) } ?: BodyPublishers.noBody()
        val uri = URI("http://127.0.0.1:$port/Api$path")
        val response = http.fetch(uri, method.name(), headers, body, timeout, MAX_BYTES)
        if (response.statusCode() != HttpStatus.OK.value()) throw BadGatewayException(UNEXPECTED)
        return try {
            json.readTree(response.body())
        } catch (_: JacksonException) {
            throw BadGatewayException(UNEXPECTED)
        }
    }

    private companion object {
        const val BOT = "/Bot/${SteamBot.ACCOUNT}"
        const val QR_CODE_LOGIN = 8
        const val LOGIN_PAGE = "https://s.team/q/"
        const val UNEXPECTED = "The bot gave an unexpected answer. The console may show why."

        /** Short, because the bots are checked one after the other. */
        val TIMEOUT: Duration = Duration.ofSeconds(5)

        /** The bot only answers when its search is over, or its break of a minute after the owner has played. */
        val PATIENCE: Duration = Duration.ofSeconds(75)

        /** The bot asks Steam first. */
        val LICENSE_TIMEOUT: Duration = Duration.ofSeconds(20)
        val STARTUP_TIME: Duration = Duration.ofMinutes(1)
        const val MAX_BYTES = 4L * 1024 * 1024
        const val MAX_GAMES = 5000
        const val MAX_CARDS = 1000
        const val MAX_NAME_LENGTH = 200
        const val HOURS_PER_DAY = 24
        val NUMBER = Regex("""\d+""")
        val TIME = Regex("""(?:(\d{1,4})\.)?(\d\d):(\d\d):\d\d(?:\.\d+)?""")
    }
}
