package io.github.cptobvs.lootpanel.cover

import com.fasterxml.jackson.annotation.JsonProperty
import io.github.cptobvs.lootpanel.bot.GameStore
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/** Knows where a store has its pictures. */
interface CoverSource {
    /** Address of a picture in landscape format, or null. Fails with a RestClientException if there is no answer. */
    fun find(game: CoverRequest): String?
}

/** The offers of the week, with the names that the bot has read there, too. */
@Component
@Order(1)
class EpicCovers(builder: RestClient.Builder) : CoverSource {
    private val http = builder.baseUrl("https://store-site-backend-static.ak.epicgames.com").build()

    override fun find(game: CoverRequest): String? {
        if (game.store != GameStore.EPIC) return null
        val offers = http.get().uri("/freeGamesPromotions?locale=en-US").retrieve().body<Promotions>()
        return offers?.data?.catalog?.searchStore?.elements.orEmpty()
            .find { it.title.isSameTitle(game.title) }
            ?.keyImages?.find { it.type in LANDSCAPE }
            ?.let { "${it.url}?w=$COVER_WIDTH&resize=1" }
    }

    private data class Promotions(val data: Data?)

    private data class Data(
        @param:JsonProperty("Catalog") val catalog: Catalog?,
    )

    private data class Catalog(
        @param:JsonProperty("searchStore") val searchStore: SearchStore?,
    )

    private data class SearchStore(val elements: List<Offer>?)

    private data class Offer(
        val title: String,
        @param:JsonProperty("keyImages") val keyImages: List<Image>?,
    )

    private data class Image(val type: String, val url: String)

    private companion object {
        val LANDSCAPE = setOf("OfferImageWide", "DieselStoreFrontWide")
    }
}

@Component
@Order(2)
class GogCovers(builder: RestClient.Builder) : CoverSource {
    private val http = builder.baseUrl("https://catalog.gog.com").build()

    override fun find(game: CoverRequest): String? {
        if (game.store != GameStore.GOG) return null
        return http.get().uri("/v1/catalog?limit=10&query=like:{title}", game.title).retrieve().body<Catalog>()
            ?.products.orEmpty()
            .find { it.title.isSameTitle(game.title) }
            ?.coverHorizontal
            ?.replace(FILE_EXTENSION, SMALL_FORMAT)
    }

    private data class Catalog(val products: List<Product>?)

    private data class Product(
        val title: String,
        @param:JsonProperty("coverHorizontal") val coverHorizontal: String?,
    )

    private companion object {
        /** The originals have several megabytes. */
        const val SMALL_FORMAT = "_product_tile_extended_432x243.jpg"
        val FILE_EXTENSION = Regex("""\.\w+$""")
    }
}

/** Has nearly all games, also those that were claimed elsewhere. */
@Component
@Order(3)
class SteamCovers(builder: RestClient.Builder) : CoverSource {
    private val http = builder.baseUrl("https://store.steampowered.com").build()

    override fun find(game: CoverRequest): String? {
        val appId = game.url?.let(STEAM_URL::find)?.groupValues?.get(1) ?: search(game.title) ?: return null
        val details = http.get().uri("/api/appdetails?filters=basic&appids={id}", appId).retrieve()
            .body<Map<String, App>>()
        return details?.get(appId)?.data?.headerImage
    }

    private fun search(title: String): String? =
        http.get().uri("/api/storesearch/?l=english&cc=US&term={title}", title.withoutEdition()).retrieve()
            .body<SearchResult>()
            ?.items.orEmpty()
            .find { it.name.isSameTitle(title) }
            ?.id

    private data class SearchResult(val items: List<Item>?)

    private data class Item(val id: String, val name: String)

    private data class App(val data: Details?)

    private data class Details(val headerImage: String?)

    private companion object {
        val STEAM_URL = Regex("""^https://store\.steampowered\.com/app/(\d+)""")
    }
}

const val COVER_WIDTH = 480

private val EDITION = Regex("""\s*[(\[].*?[)\]]|[™®©]""")
private val NOT_A_LETTER = Regex("""[^\p{L}\p{N}]+""")

/** Drop additions like `(XBOX)`. */
private fun String.withoutEdition() = replace(EDITION, "").trim()

/** A wrong picture is worse than none, so only spelling details may differ. */
fun String.isSameTitle(other: String) = simplified() == other.simplified()

private fun String.simplified() = withoutEdition().lowercase().replace(NOT_A_LETTER, "")
