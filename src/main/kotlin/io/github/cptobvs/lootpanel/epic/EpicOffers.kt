package io.github.cptobvs.lootpanel.epic

import com.fasterxml.jackson.annotation.JsonProperty
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.net.URLEncoder.encode
import java.time.Clock
import java.time.Duration
import java.time.Instant

data class EpicGame(val title: String, val endsAt: Instant)

data class UpcomingEpicGame(val title: String, val startsAt: Instant)

/**
 * @property claimUrl leads to Epic's checkout with all of these games, null if there are none
 * @property next what is free next, several games if they start together
 */
data class EpicGames(val games: List<EpicGame>, val claimUrl: String?, val next: List<UpcomingEpicGame>)

/**
 * The games that Epic gives away right now. Users claim them with one click in their own browser, where they are
 * logged in anyway. Bots mostly get a captcha there.
 */
@Component
class EpicOffers(private val clock: Clock, builder: RestClient.Builder) {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** The search refuses Java's own name. */
    private val http = builder.baseUrl("https://store-site-backend-static.ak.epicgames.com")
        .defaultHeader(HttpHeaders.USER_AGENT, "LootPanel").build()
    private var known: List<Offer> = emptyList()
    private var knownUntil: Instant = Instant.MIN

    /** All offers of the week, also those that start later. Fails with a RestClientException if there is no answer. */
    @Synchronized
    fun all(): List<Offer> {
        val now = clock.instant()
        if (now >= knownUntil) {
            val offers = http.get().uri("/freeGamesPromotions?locale=en-US").retrieve().body<Promotions>().offers()
            known = if (offers.any { it.isPlaceholder && it.freeUntil(now) != null }) resolve(offers) else offers
            knownUntil = now + KEEP
        }
        return known
    }

    /** During its sales, Epic hides the games of the coming days behind offers that nobody can claim. */
    private fun resolve(offers: List<Offer>): List<Offer> {
        val free = try {
            http.post().uri(SEARCH_URL).body(mapOf("query" to SEARCH, "variables" to mapOf("country" to COUNTRY)))
                .retrieve().body<Promotions>().offers()
        } catch (e: RestClientException) {
            logger.warn("Could not ask Epic for the games behind its placeholders: {}", e.message)
            return offers
        }
        return offers.map { offer ->
            val real = free.find {
                offer.isPlaceholder &&
                    offer.productSlug in it.offerMappings.orEmpty().map(Page::slug)
            }
            if (real == null) offer else offer.copy(id = real.id, namespace = real.namespace, isPlaceholder = false)
        }
    }

    private fun Promotions?.offers() = this?.data?.catalog?.searchStore?.elements.orEmpty()

    /** What can be claimed now, with its end. */
    fun claimable(): List<Pair<Offer, Instant>> {
        val now = clock.instant()
        return all().filter { !it.isPlaceholder && ID.matches(it.namespace) && ID.matches(it.id) }
            .mapNotNull { offer -> offer.freeUntil(now)?.let { offer to it } }
    }

    fun free(): EpicGames {
        val now = clock.instant()
        val offers = claimable()
        val upcoming = all().mapNotNull { offer -> offer.freeFrom(now)?.let { UpcomingEpicGame(offer.title, it) } }
        val query = offers.joinToString("&") { (offer) -> "offers=1-${offer.namespace}-${offer.id}" }
        return EpicGames(
            games = offers.map { (offer, end) -> EpicGame(offer.title, end) },
            // The checkout only shows an error to those who are not logged in. This page forwards all others at once.
            claimUrl = "https://www.epicgames.com/id/login?redirectUrl=${encode("$CHECKOUT?$query", Charsets.UTF_8)}"
                .takeIf { offers.isNotEmpty() },
            next = upcoming.filter { it.startsAt == upcoming.minOf(UpcomingEpicGame::startsAt) },
        )
    }

    private data class Promotions(val data: Data?)

    private data class Data(
        @param:JsonProperty("Catalog") val catalog: Catalog?,
    )

    private data class Catalog(
        @param:JsonProperty("searchStore") val searchStore: SearchStore?,
    )

    private data class SearchStore(val elements: List<Offer>?)

    data class Offer(
        val title: String,
        val id: String,
        val namespace: String,
        @param:JsonProperty("keyImages") val keyImages: List<Image>?,
        val promotions: Periods?,
        @param:JsonProperty("productSlug") val productSlug: String? = null,
        @param:JsonProperty("offerMappings") val offerMappings: List<Page>? = null,
        /** Such offers want a code. */
        @param:JsonProperty("isCodeRedemptionOnly") val isPlaceholder: Boolean = false,
    ) {
        /** Other discounts are in the same lists. */
        private val freePeriods get() = (promotions?.current.orEmpty() + promotions?.upcoming.orEmpty())
            .flatMap { it.periods.orEmpty() }.filter { it.discount?.percentage == 0 }

        fun freeUntil(now: Instant): Instant? = freePeriods.find { it.start <= now && now < it.end }?.end

        /** When it will be free next. */
        fun freeFrom(now: Instant): Instant? = freePeriods.map(Period::start).filter { it > now }.minOrNull()
    }

    /** Part of the address of a game in the store. */
    data class Page(
        @param:JsonProperty("pageSlug") val slug: String,
    )

    data class Image(val type: String, val url: String)

    data class Periods(
        @param:JsonProperty("promotionalOffers") val current: List<PeriodGroup>?,
        @param:JsonProperty("upcomingPromotionalOffers") val upcoming: List<PeriodGroup>?,
    )

    data class PeriodGroup(
        @param:JsonProperty("promotionalOffers") val periods: List<Period>?,
    )

    data class Period(
        @param:JsonProperty("startDate") val start: Instant,
        @param:JsonProperty("endDate") val end: Instant,
        @param:JsonProperty("discountSetting") val discount: Discount?,
    )

    /** What is left of the price in percent. */
    data class Discount(
        @param:JsonProperty("discountPercentage") val percentage: Int?,
    )

    companion object {
        const val SEARCH_URL = "https://store.epicgames.com/graphql"
        private val KEEP: Duration = Duration.ofMinutes(15)
        private const val CHECKOUT = "https://store.epicgames.com/purchase"
        private const val COUNTRY = "DE"
        private const val SEARCH =
            "query(\$country: String!) { Catalog { searchStore(onSale: true, priceRange: \"[0, 0]\", " +
                "count: 40, country: \$country, allowCountries: \$country) " +
                "{ elements { title id namespace offerMappings { pageSlug } } } } }"
        private val ID = Regex("[A-Za-z0-9]+")
    }
}
