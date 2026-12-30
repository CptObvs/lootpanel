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
    private lateinit var alice: User
    private lateinit var bob: User

    @BeforeEach
    fun createPlayers() {
        alice = createUser("alice")
        bob = createUser("bob")
        jdbc.sql("DELETE FROM daily_locks").update()
    }

    private fun ResultActionsDsl.text() = andReturn().response.contentAsString

    private fun xp(user: User): List<Int> = JsonPath.read(
        get("/leaderboard", user).text(),
        "$[?(@.username == '${user.username}')].total.xp",
    )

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
