package io.github.cptobvs.lootpanel.epic

import com.fasterxml.jackson.annotation.JsonProperty
import io.github.cptobvs.lootpanel.store.FreeOffer
import io.github.cptobvs.lootpanel.store.Remembered
import io.github.cptobvs.lootpanel.store.StoreOffer
import io.github.cptobvs.lootpanel.store.StoreOffers
import io.github.cptobvs.lootpanel.store.UpcomingOffer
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
    private val known = Remembered(clock, ::load)

    private class Extras(val offers: List<StoreOffer>, val until: Instant)

    /** By kind and country. */
    private val extras = mutableMapOf<String, Extras>()

    /** All offers of the week, also those that start later. Fails with a RestClientException if there is no answer. */
    fun all(): List<Offer> = known.get()

    private fun load(): List<Offer> {
        val now = clock.instant()
        val offers = http.get().uri("/freeGamesPromotions?locale=en-US").retrieve().body<Promotions>().offers()
        return if (offers.any { it.isPlaceholder && it.freeUntil(now) != null }) resolve(offers) else offers
    }

    /** During its sales, Epic hides the games of the coming days behind offers that nobody can claim. */
    private fun resolve(offers: List<Offer>): List<Offer> {
        val free = try {
            search(COUNTRY)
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

    /** Everything in the store that usually costs something and is free right now. */
    private fun search(country: String): List<Offer> =
        http.post().uri(SEARCH_URL).body(mapOf("query" to SEARCH, "variables" to mapOf("country" to country)))
            .retrieve().body<Promotions>().offers()

    /** What can be claimed now. */
    fun claimable(): List<StoreOffer> {
        val now = clock.instant()
        return all().filter { !it.isPlaceholder }
            .mapNotNull { offer ->
                offer.freeUntil(now)?.let { StoreOffer(offer.title, offer.id, it, offer.namespace) }
            }
            .filter(::isSafe)
    }

    /** The parts of addresses. */
    private fun isSafe(offer: StoreOffer) = ID.matches(offer.namespace) && ID.matches(offer.id)

    /** Games that other publishers give away for a while. Without DLCs, because they often need a game. */
    fun discounts(country: String): List<StoreOffer> = extras("discounts $country") {
        search(country).filter { it.type in GAMES && !it.isPlaceholder }.mapNotNull { offer ->
            offer.price?.end()?.let { StoreOffer(offer.title, offer.id, it, offer.namespace, isExtra = true) }
        }
    }

    /** The free games of the week for phones. Each platform has its own offer for the same game. */
    fun mobile(country: String): List<StoreOffer> = extras("mobile $country") {
        PLATFORMS.flatMap { (platform, name) ->
            val modules = http.get().uri(MOBILE_URL, country, platform).retrieve().body<Modules>()?.data.orEmpty()
            modules.filter { it.type == "freeGame" }.flatMap { it.offers.orEmpty() }.mapNotNull { offer ->
                val end = offer.content?.purchase.orEmpty().find { it.type == "Claim" }?.discount?.end
                end?.let {
                    StoreOffer("${offer.content?.title} ($name)", offer.id, it, offer.namespace, isExtra = true)
                }
            }
        }
    }

    /** Empty if Epic does not tell, because the games of the week shall not wait for them. */
    @Synchronized
    private fun extras(key: String, load: () -> List<StoreOffer>): List<StoreOffer> {
        val now = clock.instant()
        extras[key]?.takeIf { now < it.until }?.let { return it.offers }
        val offers = try {
            load().filter(::isSafe)
        } catch (e: RestClientException) {
            logger.warn("Could not ask Epic for {}: {}", key, e.message)
            emptyList()
        }
        extras[key] = Extras(offers, now + KEEP)
        return offers
    }

    fun free(): StoreOffers {
        val now = clock.instant()
        val offers = claimable()
        val upcoming = all().mapNotNull { offer -> offer.freeFrom(now)?.let { UpcomingOffer(offer.title, it) } }
        val query = offers.joinToString("&") { "offers=1-${it.namespace}-${it.id}" }
        return StoreOffers(
            games = offers.map { FreeOffer(it.title, it.endsAt) },
            // The checkout only shows an error to those who are not logged in. This page forwards all others at once.
            claimUrl = "https://www.epicgames.com/id/login?redirectUrl=${encode("$CHECKOUT?$query", Charsets.UTF_8)}"
                .takeIf { offers.isNotEmpty() },
            next = upcoming.filter { it.startsAt == upcoming.minOf(UpcomingOffer::startsAt) },
        )
    }

    private data class Modules(val data: List<Module>?)

    private data class Module(val type: String?, val offers: List<MobileOffer>?)

    private data class MobileOffer(
        @param:JsonProperty("offerId") val id: String,
        @param:JsonProperty("sandboxId") val namespace: String,
        val content: MobileContent?,
    )

    private data class MobileContent(val title: String, val purchase: List<MobilePurchase>?)

    private data class MobilePurchase(
        @param:JsonProperty("purchaseType") val type: String?,
        val discount: MobileDiscount?,
    )

    private data class MobileDiscount(
        @param:JsonProperty("discountEndDate") val end: Instant?,
    )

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
        @param:JsonProperty("offerType") val type: String? = null,
        val price: Price? = null,
    ) {
        /** Other discounts are in the same lists. */
        private val freePeriods get() = (promotions?.current.orEmpty() + promotions?.upcoming.orEmpty())
            .flatMap { it.periods.orEmpty() }.filter { it.discount?.percentage == 0 }

        fun freeUntil(now: Instant): Instant? = freePeriods.find { it.start <= now && now < it.end }?.end

        /** When it will be free next. */
        fun freeFrom(now: Instant): Instant? = freePeriods.map(Period::start).filter { it > now }.minOrNull()
    }

    /** Only the search has it. */
    data class Price(
        @param:JsonProperty("lineOffers") val lines: List<PriceLine>?,
    ) {
        fun end(): Instant? = lines.orEmpty().flatMap { it.rules.orEmpty() }.mapNotNull(PriceRule::end).minOrNull()
    }

    data class PriceLine(
        @param:JsonProperty("appliedRules") val rules: List<PriceRule>?,
    )

    data class PriceRule(
        @param:JsonProperty("endDate") val end: Instant?,
    )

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
                "{ elements { title id namespace offerType isCodeRedemptionOnly offerMappings { pageSlug } " +
                "price(country: \$country) { lineOffers { appliedRules { endDate } } } } } } }"
        private const val MOBILE_URL =
            "https://egs-platform-service.store.epicgames.com/api/v2/public/discover/home" +
                "?count=10&start=0&store=EGS&locale=en&country={country}&platform={platform}"
        private val PLATFORMS = mapOf("android" to "Android", "ios" to "iOS")
        private val GAMES = setOf("BASE_GAME", "EDITION", "BUNDLE")
        private val ID = Regex("[A-Za-z0-9]+")
    }
}
