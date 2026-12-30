package io.github.cptobvs.lootpanel.steam

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import tools.jackson.databind.JsonNode
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** A game or a DLC that costs money, but not now. Whoever adds it to their library keeps it. */
data class SteamOffer(val packageId: Long, val appId: Long, val title: String, val isExtra: Boolean)

/** What Steam gives away right now. Nobody has to be logged in to see it. */
@Component
class SteamOffers(private val clock: Clock, builder: RestClient.Builder) {
    private val http = builder.baseUrl("https://store.steampowered.com").build()
    private var known: List<SteamOffer> = emptyList()
    private var knownUntil: Instant = Instant.MIN

    /** Without an answer it is the last known list. */
    @Synchronized
    fun free(): List<SteamOffer> {
        val now = clock.instant()
        if (now >= knownUntil) {
            try {
                known = load()
                knownUntil = now + KEEP
            } catch (e: RestClientException) {
                logger.warn("Steam does not tell what is free: {}", e.message)
                knownUntil = now + RETRY
            }
        }
        return known
    }

    private fun load(): List<SteamOffer> {
        val found = http.get().uri(SEARCH).retrieve().body<JsonNode>()?.path("results_html")
            ?.stringValueOpt()?.orElse("").orEmpty()
        // The search also lists what is only cheaper.
        return found.split("</a>").filter { FREE in it }
            .mapNotNull { APP_ID.find(it)?.groupValues?.get(1) }
            .take(MAX_COUNT).mapNotNull(::details)
    }

    /** Null if it is only free to play for some days, or always free. */
    private fun details(appId: String): SteamOffer? {
        val app = http.get().uri("/api/appdetails?appids={id}&cc=de&l=english", appId).retrieve()
            .body<JsonNode>()?.path(appId)?.path("data") ?: return null
        val title = app.path("name").stringValueOpt().orElse("").replace("\u0000", "").take(MAX_TITLE_LENGTH)
        val packageId = app.path("package_groups").flatMap { it.path("subs") }.find {
            it.path("is_free_license").asBoolean(false) && it.path("price_in_cents_with_discount").asInt(-1) == 0
        }?.path("packageid")?.asLong(0) ?: 0
        val isGivenAway = app.path("price_overview").path("discount_percent").asInt(0) == ALL_OF_IT
        if (!isGivenAway || packageId <= 0 || title.isEmpty()) return null
        return SteamOffer(packageId, appId.toLong(), title, app.path("type").stringValueOpt().orElse("") != "game")
    }

    private companion object {
        val logger: Logger = LoggerFactory.getLogger(SteamOffers::class.java)
        val KEEP: Duration = Duration.ofHours(1)
        val RETRY: Duration = Duration.ofMinutes(15)
        const val SEARCH = "/search/results/?query&start=0&count=50&maxprice=free&specials=1&infinite=1&cc=de&l=english"
        const val FREE = "data-discount=\"100\""
        const val ALL_OF_IT = 100
        const val MAX_COUNT = 20
        const val MAX_TITLE_LENGTH = 200
        val APP_ID = Regex("""data-ds-appid="(\d{1,10})"""")
    }
}
