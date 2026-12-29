package io.github.cptobvs.lootpanel.epic

import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.anything
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EpicOffersTest {
    private val clock = Clock.fixed(Instant.parse("2026-01-10T12:00:00Z"), ZoneOffset.UTC)

    private fun offers(vararg elements: String): EpicOffers {
        val builder = RestClient.builder()
        val answer = """{"data": {"Catalog": {"searchStore": {"elements": [${elements.joinToString()}]}}}}"""
        // Asked twice, it would fail.
        MockRestServiceServer.bindTo(builder).build().expect(anything())
            .andRespond(withSuccess(answer, MediaType.APPLICATION_JSON))
        return EpicOffers(clock, builder)
    }

    private fun offer(title: String, id: String, start: String, percentage: Int = 0) =
        """{"title": "$title", "id": "$id", "namespace": "n1", "promotions": {"promotionalOffers": [
            {"promotionalOffers": [{"startDate": "$start", "endDate": "2026-01-15T16:00:00.000Z",
            "discountSetting": {"discountPercentage": $percentage}}]}]}}"""

    @Test
    fun `links to the checkout with everything that is free now`() {
        val started = "2026-01-08T16:00:00.000Z"
        val offers = offers(
            offer("One", "a1", started),
            offer("Two", "b2", started),
            offer("Later", "c3", "2026-01-11T16:00:00.000Z"),
            offer("Cheaper", "d4", started, percentage = 50),
            offer("Broken", "e5&x=1", started),
            """{"title": "Without", "id": "f6", "namespace": "n1", "promotions": null}""",
        )
        repeat(2) {
            val free = offers.free()
            assertEquals(listOf("One", "Two"), free.games.map(EpicGame::title))
            val checkout = "https%3A%2F%2Fstore.epicgames.com%2Fpurchase%3Foffers%3D1-n1-a1%26offers%3D1-n1-b2"
            assertEquals("https://www.epicgames.com/id/login?redirectUrl=$checkout", free.claimUrl)
        }
    }

    @Test
    fun `has no link without games`() {
        assertNull(offers().free().claimUrl)
    }
}
