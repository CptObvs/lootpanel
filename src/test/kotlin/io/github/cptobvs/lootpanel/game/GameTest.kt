package io.github.cptobvs.lootpanel.game

import com.jayway.jsonpath.JsonPath
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.event.LiveEventService
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import io.github.cptobvs.lootpanel.user.toCurrentUser
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.web.servlet.ResultActionsDsl
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class GameTest : IntegrationTest() {
    @Autowired private lateinit var json: JsonMapper

    @Autowired private lateinit var service: DuelService

    @Autowired private lateinit var events: LiveEventService

    private lateinit var alice: User
    private lateinit var bob: User

    @BeforeEach
    fun createPlayers() {
        alice = createUser("alice")
        bob = createUser("bob")
        jdbc.sql("DELETE FROM daily_locks").update()
    }

    private fun ResultActionsDsl.text() = andReturn().response.contentAsString

    private fun challenge(game: String, from: User = alice, to: User = bob) =
        post("/games/duels", from, """{"game": "$game", "opponent_id": "${to.id}"}""")

    private fun start(game: String): String =
        JsonPath.read(challenge(game).andExpect { status { isCreated() } }.text(), "$.id")

    private fun dig(id: String, user: User, cell: Int) = post("/games/duels/$id/dig", user, """{"cell": $cell}""")

    private fun send(id: String, user: User, vararg bots: Int) =
        post("/games/duels/$id/bots", user, """{"bots": ${bots.toList()}}""")

    private fun chests(id: String): List<Int> = json.readValue<HuntState>(
        jdbc.sql("SELECT state FROM duels WHERE id = ?").param(id).query(String::class.java).single(),
    ).chests.toList()

    private fun xp(user: User): List<Int> = JsonPath.read(
        get("/leaderboard", user).text(),
        "$[?(@.username == '${user.username}')].total.xp",
    )

    @Test
    fun `plays a treasure hunt to the end`() {
        val id = start("hunt")
        val chests = chests(id)
        challenge("hunt", from = bob, to = alice).andExpect { status { isConflict() } }
        dig(id, alice, 0).andExpect { status { isConflict() } }
        dig(id, bob, 49).andExpect { status { isBadRequest() } }
        val first = dig(id, bob, chests[0]).andExpect {
            status { isOk() }
            jsonPath("$.hunt.my_chests") { value(1) }
            jsonPath("$.hunt.hidden.length()") { value(0) }
            jsonPath("$.my_turn") { value(true) }
        }.text()
        assertEquals(1, JsonPath.read<List<Int>>(first, "$.hunt.open[*].cell").size)
        assertFalse("chests\":[" in first)
        dig(id, bob, chests[0]).andExpect { status { isConflict() } }
        for (chest in chests.slice(1..4)) dig(id, bob, chest).andExpect { status { isOk() } }
        dig(id, bob, chests[5]).andExpect {
            jsonPath("$.status") { value("finished") }
            jsonPath("$.result") { value("won") }
            jsonPath("$.hunt.hidden.length()") { value(5) }
        }
        dig(id, bob, chests[6]).andExpect { status { isConflict() } }
        get("/games", alice).andExpect {
            jsonPath("$.duels[0].result") { value("lost") }
            jsonPath("$.duels[0].hunt.their_chests") { value(6) }
            jsonPath("$.players.length()") { value(1) }
            jsonPath("$.players[0].username") { value("bob") }
        }
        assertEquals(listOf(10), xp(bob))
        assertEquals(listOf(5), xp(alice))

        // The same opponent gives experience once a day.
        val again = start("hunt")
        chests(again).take(6).forEach { dig(again, bob, it) }
        assertEquals(listOf(10), xp(bob))
    }

    @Test
    fun `does not let anybody flood others with challenges`() {
        repeat(6) { post("/games/duels/${start("heist")}/give-up", alice).andExpect { status { isOk() } } }
        challenge("heist").andExpect { status { isTooManyRequests() } }
        challenge("heist", from = bob, to = alice).andExpect { status { isCreated() } }
    }

    @Test
    fun `keeps the bots of a heist secret`() {
        val id = start("heist")
        send(id, alice, 9, 0, 0, 0, 0).andExpect { status { isBadRequest() } }
        send(id, alice, 10, 0, 0, 0, 0).andExpect {
            status { isOk() }
            jsonPath("$.my_turn") { value(false) }
        }
        send(id, alice, 0, 10, 0, 0, 0).andExpect { status { isConflict() } }
        val seen = get("/games", bob).andExpect {
            jsonPath("$.duels[0].heist.opponent_ready") { value(true) }
            jsonPath("$.duels[0].heist.theirs") { value(null) }
        }.text()
        assertFalse("10" in JsonPath.read<Any>(seen, "$.duels[0].heist").toString())
        send(id, bob, 0, 4, 2, 2, 2).andExpect {
            jsonPath("$.status") { value("finished") }
            jsonPath("$.result") { value("won") }
            jsonPath("$.heist.theirs[0]") { value(10) }
        }
        val next = start("heist")
        get("/games", bob).andExpect {
            jsonPath("$.duels[0].id") { value(next) }
            jsonPath("$.duels[0].heist.earlier[0].bots[0]") { value(10) }
        }
    }

    @Test
    fun `is nobody else's business`() {
        val admin = createUser("admin", UserRole.ADMIN)
        val received = listOf(bob, admin).map { user ->
            MockHttpServletResponse().also { response ->
                val stream = events.subscribe(user.toCurrentUser())
                Thread.ofVirtual().start { stream.writeTo(response) }
            }
        }
        val id = start("hunt")
        eventually { assertContains(received[0].contentAsString, "event: duel\ndata: {\"id\":\"$id\"}\n\n") }
        assertFalse("event:" in received[1].contentAsString)
        dig(id, admin, 0).andExpect { status { isNotFound() } }
        post("/games/duels/$id/give-up", admin).andExpect { status { isNotFound() } }
        send(id, bob, 2, 2, 2, 2, 2).andExpect { status { isNotFound() } }
        get("/games", admin).andExpect { jsonPath("$.duels.length()") { value(0) } }
        get("/games", null).andExpect { status { isUnauthorized() } }
        challenge("hunt", from = alice, to = alice).andExpect { status { isBadRequest() } }
    }

    @Test
    fun `ends duels that nobody plays`() {
        val ignored = start("hunt")
        val left = start("heist")
        send(left, bob, 2, 2, 2, 2, 2).andExpect { status { isOk() } }
        service.cleanUp()
        for (i in 0..1) get("/games", bob).andExpect { jsonPath("$.duels[$i].status") { value("open") } }
        jdbc.sql("UPDATE duels SET changed_at = '2026-01-01 00:00:00+00'").update()
        service.cleanUp()
        get("/games", bob).andExpect {
            jsonPath("$.duels[?(@.id == '$ignored')].status") { value("cancelled") }
            jsonPath("$.duels[?(@.id == '$left')].result") { value("won") }
        }
        jdbc.sql("UPDATE duels SET changed_at = '2020-01-01 00:00:00+00'").update()
        service.cleanUp()
        get("/games", bob).andExpect { jsonPath("$.duels.length()") { value(0) } }
    }

    @Test
    fun `opens the lock of the day`() {
        val lock = get("/games/lock", alice).andExpect {
            jsonPath("$.status") { value("playing") }
            jsonPath("$.code") { value(null) }
        }.text()
        val day = JsonPath.read<String>(lock, "$.day")
        val code = jdbc.sql("SELECT code FROM daily_locks").query(String::class.java).single()
        val wrong = code.map { if (it == '0') '1' else '0' }.joinToString("")

        fun guess(user: User, guess: String, on: String = day) =
            post("/games/lock", user, """{"day": "$on", "guess": "$guess"}""")
        guess(alice, wrong, on = "2020-01-01").andExpect { status { isConflict() } }
        guess(alice, "0129").andExpect { status { isBadRequest() } }
        guess(alice, wrong).andExpect {
            jsonPath("$.guesses.length()") { value(1) }
            jsonPath("$.guesses[0].placed") { value(0) }
            jsonPath("$.code") { value(null) }
            jsonPath("$.others.length()") { value(0) }
        }
        guess(alice, code).andExpect {
            jsonPath("$.status") { value("solved") }
            jsonPath("$.code") { value(code) }
        }
        guess(alice, wrong).andExpect { status { isConflict() } }
        assertEquals(listOf(10), xp(alice))

        repeat(Lock.GUESSES) { guess(bob, wrong).andExpect { status { isOk() } } }
        get("/games/lock", bob).andExpect {
            jsonPath("$.status") { value("failed") }
            jsonPath("$.others[0].username") { value("alice") }
            jsonPath("$.others[0].guesses") { value(2) }
        }
    }
}
