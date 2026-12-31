package io.github.cptobvs.lootpanel.cover

import io.github.cptobvs.lootpanel.common.TooManyRequestsException
import org.hamcrest.Matchers.startsWith
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.MediaType
import org.springframework.test.web.client.ExpectedCount
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.ResponseCreator
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withServerError
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import java.time.Clock
import kotlin.test.assertEquals

class GameSearchTest {
    private fun search(steam: ResponseCreator, gog: ResponseCreator): GameSearch {
        val builder = RestClient.builder()
        val steamServer = RestClient.builder()
        MockRestServiceServer.bindTo(steamServer).build()
            .expect(ExpectedCount.manyTimes(), requestTo(startsWith("https://store.steampowered.com/api/storesearch/")))
            .andRespond(steam)
        MockRestServiceServer.bindTo(builder).build()
            .expect(ExpectedCount.manyTimes(), requestTo(startsWith("https://catalog.gog.com/v1/catalog")))
            .andRespond(gog)
        return GameSearch(listOf(SteamCovers(steamServer), GogCovers(builder)), Clock.systemUTC())
    }

    private fun json(text: String) = withSuccess(text, MediaType.APPLICATION_JSON)

    private val steam = json("""{"items": [{"id": 1, "name": "The Star Ferry"}, {"id": 2, "name": "Star Ferry"}]}""")
    private val gog = json(
        """{"products": [
            {"title": "Star Ferry", "storeLink": "https://www.gog.com/en/game/star_ferry"},
            {"title": "Star Trap", "storeLink": "https://evil.example/game/star"}
        ]}""",
    )

    @Test
    fun `finds games in both stores and only links their pages`() {
        assertEquals(
            listOf(
                "https://www.gog.com/game/star_ferry",
                "https://store.steampowered.com/app/2",
                "https://store.steampowered.com/app/1",
            ),
            search(steam, gog).search("alice", "star").map { it.url },
        )
    }

    @Test
    fun `one store is enough`() {
        assertEquals(2, search(steam, withServerError()).search("alice", "star").size)
    }

    @Test
    fun `nobody can flood the stores`() {
        val games = search(steam, gog)
        repeat(40) { games.search("alice", "star") }
        assertThrows<TooManyRequestsException> { games.search("alice", "star") }
        assertEquals(3, games.search("bob", "star").size)
    }
}
