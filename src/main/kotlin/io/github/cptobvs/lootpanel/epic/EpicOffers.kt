package io.github.cptobvs.lootpanel.epic

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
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
    private val http = builder.baseUrl("https://store-site-backend-static.ak.epicgames.com").build()
    private var known: List<Offer> = emptyList()
    private var knownUntil: Instant = Instant.MIN

    /** All offers of the week, also those that start later. Fails with a RestClientException if there is no answer. */
    @Synchronized
    fun all(): List<Offer> {
        val now = clock.instant()
        if (now >= knownUntil) {
            known = http.get().uri("/freeGamesPromotions?locale=en-US").retrieve().body<Promotions>()
                ?.data?.catalog?.searchStore?.elements.orEmpty()
            knownUntil = now + KEEP
        }
        return known
    }

    fun free(): EpicGames {
        val now = clock.instant()
        val offers = all().mapNotNull { offer -> offer.freeUntil(now)?.let { offer to it } }
            .filter { (offer) -> ID.matches(offer.namespace) && ID.matches(offer.id) }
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
    ) {
        /** Other discounts are in the same lists. */
        private val freePeriods get() = (promotions?.current.orEmpty() + promotions?.upcoming.orEmpty())
            .flatMap { it.periods.orEmpty() }.filter { it.discount?.percentage == 0 }

        fun freeUntil(now: Instant): Instant? = freePeriods.find { it.start <= now && now < it.end }?.end

        /** When it will be free next. */
        fun freeFrom(now: Instant): Instant? = freePeriods.map(Period::start).filter { it > now }.minOrNull()
    }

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

    private companion object {
        val KEEP: Duration = Duration.ofMinutes(15)
        const val CHECKOUT = "https://store.epicgames.com/purchase"
        val ID = Regex("[A-Za-z0-9]+")
    }
}
