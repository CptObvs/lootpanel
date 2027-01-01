package io.github.cptobvs.lootpanel.shop

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.cover.GameSearch
import io.github.cptobvs.lootpanel.cover.SearchableStore
import io.github.cptobvs.lootpanel.cover.StoreGame
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.web.client.RestClientException
import java.time.Clock
import kotlin.test.assertEquals

class ShopLinksTest : IntegrationTest() {
    @Autowired private lateinit var shop: ShopRepository

    @Autowired private lateinit var service: ShopService

    private var searches = 0

    private fun store(store: GameStore, page: String) = object : SearchableStore {
        override fun search(text: String): List<StoreGame> {
            searches++
            if (text == "Nobody answers") throw RestClientException("down")
            return listOf(StoreGame(store, "Moss Garden 2", page + "2"), StoreGame(store, "Moss Garden", page + "1"))
        }
    }

    @Test
    fun `finds the page of games that nobody has linked`() {
        fun add(title: String, note: String, url: String? = null) =
            service.add(RewardRequest(title, note, price = 0, listOf("AAAA-BBBB"), url))
        add("moss garden", "any")
        add("Moss Garden", "Key for GoG")
        add("Moss Garden", "chosen", "$STEAM/app/9")
        add("Moss", "only a part")
        add("Nobody answers", "")
        val stores = listOf(store(GameStore.STEAM, "$STEAM/app/"), store(GameStore.GOG, "$GOG/game/moss_"))
        val links = ShopLinks(shop, GameSearch(stores, Clock.systemUTC()), Clock.systemUTC())
        repeat(2) { links.check() }

        val expected = mapOf(
            "any" to "$STEAM/app/1",
            "Key for GoG" to "$GOG/game/moss_1",
            "chosen" to "$STEAM/app/9",
            "only a part" to null,
            "" to null,
        )
        assertEquals(expected, shop.findRewards().associate { it.note to it.url })
        // Once for each of the four without a link, at both stores.
        assertEquals(8, searches)

        // The buyer keeps the link.
        val buyer = createUser("alice")
        val reward = shop.findRewards().single { it.note == "any" }
        assertEquals("$STEAM/app/1", service.buy(buyer.id, reward.id, BuyRequest(0)).url)
        assertEquals("$STEAM/app/1", service.shop(buyer.id).purchases.single().url)
    }

    private companion object {
        const val STEAM = "https://store.steampowered.com"
        const val GOG = "https://www.gog.com"
    }
}
