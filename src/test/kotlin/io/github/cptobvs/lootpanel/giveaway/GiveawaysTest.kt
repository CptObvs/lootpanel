package io.github.cptobvs.lootpanel.giveaway

import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.anything
import org.springframework.test.web.client.response.MockRestResponseCreators.withServerError
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals

class GiveawaysTest {
    private var now = Instant.parse("2026-01-10T12:00:00Z")
    private val clock = object : Clock() {
        override fun instant() = now

        override fun getZone() = ZoneOffset.UTC

        override fun withZone(zone: ZoneId) = this
    }
    private val builder = RestClient.builder()
    private val server = MockRestServiceServer.bindTo(builder).build()
    private val giveaways = Giveaways(clock, builder)

    private fun entry(title: String, end: String = "N/A", url: String = URL, type: String = "Game") =
        """{"title": "$title", "type": "$type", "worth": "N/A", "platforms": "PC", "end_date": "$end", "open_giveaway_url": "$url"}"""

    private fun answer(vararg entries: String) {
        val list = entries.joinToString(",", "[", "]")
        server.expect(anything()).andRespond(withSuccess(list, MediaType.APPLICATION_JSON))
    }

    @Test
    fun `reads what the stores give away`() {
        answer(
            """{"title": "Fish &amp; Ships (Epic Games) Giveaway", "type": "Game", "worth": "$24.99", "platforms": "PC, Epic Games Store",
                "end_date": "2026-01-12 23:59:00", "open_giveaway_url": "https://www.gamerpower.com/open/fish-ships"}""",
            entry("Hat Key Giveaway", type = "DLC"),
            entry("Playtest", type = "Early Access"),
            entry("Moosburg (Steam) Key Giveaway"),
            entry("Over", end = "2026-01-08 23:59:00"),
            entry("No date", end = "soon"),
            entry("Foreign", url = "https://example.com/open/a"),
            entry("Script", url = "javascript:alert(1)//https://www.gamerpower.com/open/a"),
            "{}",
        )
        val games = giveaways.all()
        val url = "https://www.gamerpower.com/open/fish-ships"
        val end = LocalDate.parse("2026-01-12")
        val fish = Giveaway("Fish & Ships", GiveawayKind.GAME, listOf("Epic Games Store"), "$24.99", end, url)
        assertEquals(fish, games.first())
        assertEquals(listOf("Fish & Ships", "Moosburg", "No date", "Hat"), games.map(Giveaway::title))
        assertEquals(listOf(GiveawayKind.EXTRA), games.drop(3).map(Giveaway::kind))
        assertEquals(listOf(null, null, null), games.drop(1).map(Giveaway::endsOn))
        assertEquals(games, giveaways.all()) // Asked twice, it would fail.
    }

    @Test
    fun `keeps the list while there is no answer`() {
        server.expect(anything()).andRespond(withServerError())
        answer(entry("One"))
        server.expect(anything()).andRespond(withServerError())
        server.expect(anything()).andRespond(
            withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body("""{"status": 0}"""),
        )
        repeat(2) { assertEquals(emptyList(), giveaways.all()) }
        now += Duration.ofHours(1)
        assertEquals(1, giveaways.all().size)
        now += Duration.ofHours(1)
        assertEquals(1, giveaways.all().size)
        now += Duration.ofHours(1)
        assertEquals(emptyList(), giveaways.all())
    }

    private companion object {
        const val URL = "https://www.gamerpower.com/open/a-1"
    }
}
