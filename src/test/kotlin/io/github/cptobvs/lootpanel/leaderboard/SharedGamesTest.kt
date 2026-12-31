package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.cover.SteamCovers
import io.github.cptobvs.lootpanel.results.GameState
import io.github.cptobvs.lootpanel.steam.SteamClaim
import io.github.cptobvs.lootpanel.steam.SteamClaimRepository
import io.github.cptobvs.lootpanel.steam.SteamModes
import io.github.cptobvs.lootpanel.steam.SteamOffer
import io.github.cptobvs.lootpanel.user.User
import org.hamcrest.Matchers.startsWith
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import java.time.Instant
import kotlin.test.assertEquals

class SharedGamesTest : IntegrationTest() {
    @Autowired private lateinit var claims: SteamClaimRepository

    @Autowired private lateinit var botGames: BotGames

    @Autowired private lateinit var modes: GameModeRepository

    private val builder = RestClient.builder()
    private val steam = MockRestServiceServer.bindTo(builder).build()
    private val games by lazy {
        SharedGamesServiceImpl(users, instances, botGames, modes, SteamModes(SteamCovers(builder), builder))
    }

    @BeforeEach
    fun forgetGames() {
        jdbc.sql("DELETE FROM game_modes").update()
    }

    private fun createOwner(name: String, vararg owned: Pair<String, GameState>): User {
        val user = createUser(name)
        post("/instances", user, """{"miner_type": "SteamCardFarmer", "steam_login": "$name"}""")
            .andExpect { status { isCreated() } }
        val bot = instances.findByUserIdOrderByCreatedAt(user.id).single()
        owned.forEachIndexed { index, (title, state) ->
            val offer = SteamOffer(index.toLong(), index.toLong(), title, isExtra = false)
            claims.save(bot.id, SteamClaim(offer, state, "", Instant.now()))
        }
        return user
    }

    private fun answer(body: String) = steam.expect(requestTo(startsWith("https://store.steampowered.com/api/")))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON))

    private fun answerGame(id: Int, title: String, category: Int) {
        answer("""{"items": [{"id": $id, "name": "$title - Soundtrack"}, {"id": ${id + 1}, "name": "$title"}]}""")
        answer("""{"${id + 1}": {"success": true, "data": {"type": "game", "categories": [{"id": $category}]}}}""")
    }

    @Test
    fun `lists what several visible users can play together`() {
        val alice = createOwner("alice", "Overcooked! 2" to GameState.CLAIMED, "Alone" to GameState.CLAIMED)
        val bob = createOwner("bob", "Overcooked® 2" to GameState.OWNED, "Alone" to GameState.CLAIMED)
        val _ = createOwner("carol", "Overcooked! 2" to GameState.OPEN, "Hers" to GameState.CLAIMED)
        answer("null") // Steam is asked too often.
        games.refresh()
        steam.reset()
        assertEquals(emptyList(), games.list())

        // The order is that of the claims, the newest first.
        val names = listOf("Alone" to 2, "Overcooked! 2" to 38)
        names.forEach { (title, category) -> answerGame(10, title, category) }
        // Asked twice, it would fail.
        repeat(2) { games.refresh() }
        steam.verify()
        assertEquals(listOf(listOf("alice", "bob")), games.list().map(SharedGame::owners))

        put("/leaderboard/visibility", bob, """{"visible": false}""").andExpect { status { isNoContent() } }
        assertEquals(emptyList(), games.list())
        put("/leaderboard/visibility", bob, """{"visible": true}""")
        assertEquals(1, games.list().size)
        users.save(users.findById(alice.id).orElseThrow().apply { blocked = true })
        assertEquals(emptyList(), games.list())
        get("/leaderboard/shared-games", bob).andExpect { jsonPath("$.length()") { value(0) } }
        get("/leaderboard/shared-games", null).andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `remembers games that Steam does not know`() {
        repeat(2) { createOwner("user$it", "Unknown" to GameState.CLAIMED) }
        answer("""{"total": 0, "items": []}""")
        repeat(2) { games.refresh() }
        steam.verify()
        assertEquals(mapOf("unknown" to false), modes.findAll())
        assertEquals(emptyList(), games.list())
    }
}
