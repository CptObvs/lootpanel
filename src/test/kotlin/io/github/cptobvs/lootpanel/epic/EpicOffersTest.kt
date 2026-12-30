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
import kotlin.test.assertContains
import kotlin.test.assertEquals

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
    fun `links to the checkout of everything that is free now`() {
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
            val checkout = "https%3A%2F%2Fstore.epicgames.com%2Fpurchase%3Foffers%3D1-n1-"
            val url = "https://www.epicgames.com/id/login?redirectUrl=$checkout"
            assertEquals(mapOf("One" to "${url}a1", "Two" to "${url}b2"), offers.claimUrls())
        }
    }

    @Test
    fun `finds the games behind placeholders`() {
        fun placeholder(title: String, slug: String) = offer(title, "p1", "2026-01-08T16:00:00.000Z")
            .replaceFirst("{", """{"isCodeRedemptionOnly": true, "productSlug": "$slug", """)
        val week = listOf(placeholder("Hidden", "hidden-1"), placeholder("Unknown", "[]")).joinToString()
        val real = """{"title": "Hidden", "id": "real", "namespace": "n2",
            "offerMappings": [{"pageSlug": "hidden-1"}]}"""
        val builder = RestClient.builder()
        val server = MockRestServiceServer.bindTo(builder).build()
        listOf(week, real).forEach {
            val answer = """{"data": {"Catalog": {"searchStore": {"elements": [$it]}}}}"""
            server.expect(anything()).andRespond(withSuccess(answer, MediaType.APPLICATION_JSON))
        }
        val offers = EpicOffers(clock, builder)
        assertContains(offers.claimUrls().getValue("Hidden"), "1-n2-real")
        assertEquals("real", offers.claimable().single().id)
    }
}
