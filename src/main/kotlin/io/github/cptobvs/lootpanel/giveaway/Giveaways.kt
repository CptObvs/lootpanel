package io.github.cptobvs.lootpanel.giveaway

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import org.springframework.web.util.HtmlUtils.htmlUnescape
import tools.jackson.databind.JsonNode
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

enum class GiveawayKind(
    @get:JsonValue override val value: String,
) : NamedValue {
    GAME("game"),

    /** A DLC or items for a game. */
    EXTRA("extra"),
}

/**
 * Something that a store gives away for good.
 *
 * @property worth the usual price, for example "$24.99"
 * @property endsOn null if nobody knows
 */
data class Giveaway(
    val title: String,
    val kind: GiveawayKind,
    val platforms: List<String>,
    val worth: String?,
    val endsOn: LocalDate?,
    val url: String,
)

/** The free games and extras of all stores from GamerPower, which wants to be named and linked as the source. */
@Component
class Giveaways(private val clock: Clock, builder: RestClient.Builder) {
    private val http = builder.baseUrl("https://www.gamerpower.com").build()
    private var known: List<Giveaway> = emptyList()
    private var knownUntil: Instant = Instant.MIN

    /** The newest first. Without an answer it is the last known list. */
    @Synchronized
    fun all(): List<Giveaway> {
        val now = clock.instant()
        if (now >= knownUntil) {
            try {
                known = load()
                knownUntil = now + KEEP
            } catch (e: RestClientException) {
                logger.warn("GamerPower does not answer: {}", e.message)
                knownUntil = now + RETRY
            }
        }
        // The dates have no time zone, so a game stays until the day is over everywhere.
        val yesterday = LocalDate.ofInstant(now, ZoneOffset.UTC).minusDays(1)
        return known.filter { it.endsOn == null || it.endsOn >= yesterday }
    }

    /** Without giveaways the answer is an object with a message instead of a list. */
    private fun load() = http.get().uri("/api/giveaways").retrieve().body<JsonNode>()
        ?.takeIf(JsonNode::isArray)?.mapNotNull(::toGiveaway).orEmpty()
        .groupBy(Giveaway::kind).flatMap { (_, sameKind) -> sameKind.take(MAX_COUNT) }

    private fun toGiveaway(entry: JsonNode): Giveaway? {
        fun text(name: String) = entry.path(name).stringValueOpt().orElse("").let(::htmlUnescape).trim()
            .takeIf { it.isNotEmpty() && it != UNKNOWN }?.take(MAX_LENGTH)
        val platforms = text("platforms").orEmpty().split(", ").filter(String::isNotEmpty)
        return Giveaway(
            title = text("title")?.replace(SUFFIX, "") ?: return null,
            // Playtests and betas end, and apps are no loot.
            kind = KINDS[text("type")] ?: return null,
            platforms = (platforms - "PC").ifEmpty { platforms },
            worth = text("worth"),
            endsOn = text("end_date")?.let(::toDate),
            url = text("open_giveaway_url")?.takeIf(URL::matches) ?: return null,
        )
    }

    private fun toDate(time: String): LocalDate? = try {
        LocalDate.parse(time.substringBefore(' '))
    } catch (_: DateTimeParseException) {
        null
    }

    private companion object {
        val logger: Logger = LoggerFactory.getLogger(Giveaways::class.java)
        val KEEP: Duration = Duration.ofHours(1)
        val RETRY: Duration = Duration.ofMinutes(15)
        const val MAX_COUNT = 100
        const val MAX_LENGTH = 200
        const val UNKNOWN = "N/A"

        val KINDS = mapOf("Game" to GiveawayKind.GAME, "DLC" to GiveawayKind.EXTRA)

        /** "Moosburg (Steam) Key Giveaway", the store is in the platforms. */
        val SUFFIX = Regex("""( \([^()]*\))?( Key)? Giveaway$""")
        val URL = Regex("""https://www\.gamerpower\.com/open/[A-Za-z0-9_-]+""")
    }
}
