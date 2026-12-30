package io.github.cptobvs.lootpanel.steam

import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import kotlin.test.assertEquals

class SteamOffersTest {
    private val builder = RestClient.builder()
    private val server = MockRestServiceServer.bindTo(builder).build()

    private fun answer(path: String, body: String) {
        server.expect(requestTo("https://store.steampowered.com$path"))
            .andRespond(withSuccess(body, MediaType.APPLICATION_JSON))
    }

    private fun row(id: Int, discount: Int) =
        """<a href="#" data-ds-appid="$id"><div data-discount="$discount"></div></a>"""

    private fun app(id: Int, type: String, discount: Int, subs: String) = answer(
        "/api/appdetails?appids=$id&cc=de&l=english",
        """{"$id": {"data": {"type": "$type", "name": "App $id", "price_overview": {"discount_percent": $discount},
            "package_groups": [{"subs": [$subs]}]}}}""",
    )

    private fun sub(id: Int, isFree: Boolean, price: Int) =
        """{"packageid": $id, "is_free_license": $isFree, "price_in_cents_with_discount": $price}"""

    @Test
    fun `finds what is given away for good`() {
        val rows = row(1, 100) + row(2, 80) + row(3, 100) + row(4, 100)
        answer(
            "/search/results/?query&start=0&count=50&maxprice=free&specials=1&infinite=1&cc=de&l=english",
            JsonMapper.shared().writeValueAsString(mapOf("results_html" to rows)),
        )
        app(1, "game", 100, sub(10, isFree = false, 999) + "," + sub(11, isFree = true, 0))
        app(3, "dlc", 100, sub(31, isFree = true, 0))
        app(4, "game", 0, sub(41, isFree = true, 0)) // Only free to play for some days.
        val offers = SteamOffers(Clock.systemUTC(), builder)
        val expected = listOf(SteamOffer(11, 1, "App 1", isExtra = false), SteamOffer(31, 3, "App 3", isExtra = true))
        // Asked twice, it would fail.
        repeat(2) { assertEquals(expected, offers.free()) }
        server.verify()
    }
}
