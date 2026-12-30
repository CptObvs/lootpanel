package io.github.cptobvs.lootpanel.community

import com.jayway.jsonpath.JsonPath
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.chat.ChatService
import io.github.cptobvs.lootpanel.leaderboard.Experience
import io.github.cptobvs.lootpanel.leaderboard.GameReward
import io.github.cptobvs.lootpanel.leaderboard.Level
import io.github.cptobvs.lootpanel.leaderboard.OpenedChest
import io.github.cptobvs.lootpanel.leaderboard.currentStreak
import io.github.cptobvs.lootpanel.leaderboard.longestStreak
import io.github.cptobvs.lootpanel.results.DailyPoints
import io.github.cptobvs.lootpanel.user.UserRole
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CommunityTest : IntegrationTest() {
    @Autowired private lateinit var chat: ChatService

    private val today = LocalDate.of(2026, 1, 10)

    @Test
    fun `only a part of each day gives experience`() {
        val points = listOf(DailyPoints(today, change = 95_000, gained = 100_000))
        assertEquals(30, Experience.of(emptyList(), emptyList(), points, emptyList(), emptyList()))
        val spent = listOf(DailyPoints(today, -500, 500))
        assertEquals(5, Experience.of(emptyList(), emptyList(), spent, emptyList(), emptyList()))
        assertEquals(50, Experience.of(emptyList(), List(50) { today }, emptyList(), emptyList(), emptyList()))
        val yesterday = today.minusDays(1)
        val drops = listOf(today, today, yesterday)
        assertEquals(75, Experience.of(emptyList(), drops, emptyList(), emptyList(), emptyList()))
        val games = List(9) { today } + yesterday + null
        assertEquals(5 * 40, Experience.of(games, emptyList(), emptyList(), emptyList(), emptyList()))
        val chests = listOf(OpenedChest(today, 30))
        assertEquals(30, Experience.of(emptyList(), emptyList(), emptyList(), chests, emptyList()))
        val played = listOf(today, today, yesterday).map { GameReward(it, "lock", 25) }
        assertEquals(65, Experience.of(emptyList(), emptyList(), emptyList(), emptyList(), played))
    }

    @Test
    fun `levels take longer and longer`() {
        assertEquals(Level(1, 0, 100), Experience.level(0))
        assertEquals(Level(1, 0, 100), Experience.level(99))
        assertEquals(Level(2, 100, 300), Experience.level(100))
        assertEquals(Level(4, 600, 1000), Experience.level(999))
    }

    @Test
    fun `counts days in a row`() {
        val days = setOf(1L, 2L, 5L, 6L, 7L).map(today::minusDays).toSet()
        assertEquals(2, currentStreak(days, today))
        assertEquals(3, currentStreak(days + today, today))
        assertEquals(0, currentStreak(days, today.plusDays(1)))
        assertEquals(3, longestStreak(days))
        assertEquals(0, longestStreak(emptySet()))
    }

    @Test
    fun `opens one chest a day`() {
        val alice = createUser("alice")
        get("/leaderboard/chest", alice).andExpect {
            jsonPath("$.xp") { value(null) }
            jsonPath("$.streak") { value(0) }
        }

        fun open(): Int = JsonPath.read(
            post("/leaderboard/chest", alice).andExpect { status { isOk() } }.andReturn().response.contentAsString,
            "$.xp",
        )
        val xp = open()
        repeat(5) { assertEquals(xp, open()) }
        get("/leaderboard", alice).andExpect {
            jsonPath("$[0].username") { value("alice") }
            jsonPath("$[0].total.xp") { value(xp) }
            jsonPath("$[0].longest_streak") { value(1) }
        }
        val bob = createUser("bob")
        get("/leaderboard/chest", bob).andExpect { jsonPath("$.xp") { value(null) } }

        put("/leaderboard/visibility", alice, """{"visible": false}""").andExpect { status { isNoContent() } }
        get("/leaderboard", bob).andExpect { jsonPath("$.length()") { value(0) } }
        get("/leaderboard", alice).andExpect { jsonPath("$.length()") { value(1) } }
        get("/auth/me", alice).andExpect { jsonPath("$.on_leaderboard") { value(false) } }
    }

    @Test
    fun `being there counts once in five minutes and pays no coins`() {
        val alice = createUser("alice")
        repeat(3) { post("/leaderboard/visit", alice).andExpect { status { isNoContent() } } }
        // Another few minutes may just have begun.
        val visits = jdbc.sql("SELECT count(*) FROM game_rewards").query(Int::class.java).single()
        assertTrue(visits in 1..2)
        repeat(12) {
            jdbc.sql(
                "INSERT INTO game_rewards (user_id, day, source, xp) SELECT user_id, day, ?, 2 FROM game_rewards LIMIT 1",
            )
                .param("visit-$it").update()
        }
        post("/leaderboard/visit", alice).andExpect { status { isNoContent() } }
        assertEquals(visits + 12, jdbc.sql("SELECT count(*) FROM game_rewards").query(Int::class.java).single())
        get("/leaderboard", alice).andExpect {
            jsonPath("$[0].visits") { value(1) }
            jsonPath("$[0].locks") { value(0) }
        }
        get("/shop", alice).andExpect { jsonPath("$.coins") { value(0) } }
    }

    @Test
    fun `a badge is there for a day`() {
        val alice = createUser("alice")
        jdbc.sql("UPDATE users SET coins = 160 WHERE id = ?").param(alice.id).update()
        post("/shop/extras", alice, """{"extra": "badge"}""").andExpect { status { isBadRequest() } }
        post("/shop/extras", alice, """{"extra": "badge", "badge": "boss"}""").andExpect { status { isNoContent() } }
        get("/shop", alice).andExpect { jsonPath("$.coins") { value(80) } }
        post("/chat", alice, """{"message": "Hi"}""").andExpect { jsonPath("$.badge") { value("boss") } }
        get("/chat", alice).andExpect { jsonPath("$[0].badge") { value("boss") } }
        jdbc.sql("UPDATE users SET badge_until = '2020-01-01 00:00:00+00'").update()
        get("/chat", alice).andExpect { jsonPath("$[0].badge") { value(null) } }
    }

    @Test
    fun `everyone can write, but only delete their own messages`() {
        val alice = createUser("alice")
        val bob = createUser("bob")
        get("/chat", null).andExpect { status { isUnauthorized() } }
        post("/chat", alice, """{"message": "  <b>Hi</b> "}""").andExpect { status { isCreated() } }
        post("/chat", bob, """{"message": "Hello"}""").andExpect { status { isCreated() } }
        post("/chat", bob, """{"message": "  "}""").andExpect { status { isBadRequest() } }
        post("/chat", bob, """{"message": "${"a".repeat(301)}"}""").andExpect { status { isBadRequest() } }

        val messages = get("/chat", bob).andExpect {
            jsonPath("$[0].username") { value("alice") }
            jsonPath("$[0].message") { value("<b>Hi</b>") }
            jsonPath("$[1].message") { value("Hello") }
        }.andReturn().response.contentAsString
        val (first, second) = JsonPath.read<List<String>>(messages, "$[*].id")
        delete("/chat/$first", bob).andExpect { status { isForbidden() } }
        delete("/chat/$second", bob).andExpect { status { isNoContent() } }
        delete("/chat/$second", bob).andExpect { status { isNotFound() } }
        delete("/chat/$first", createUser("admin", UserRole.ADMIN)).andExpect { status { isNoContent() } }
        get("/chat", bob).andExpect { jsonPath("$.length()") { value(0) } }
    }

    @Test
    fun `forgets old messages`() {
        val alice = createUser("alice")
        repeat(2) { post("/chat", alice, """{"message": "$it"}""").andExpect { status { isCreated() } } }
        jdbc.sql("UPDATE chat_messages SET sent_at = '2020-01-01 00:00:00+00' WHERE message = '0'").update()
        chat.deleteOld()
        get("/chat", alice).andExpect {
            jsonPath("$.length()") { value(1) }
            jsonPath("$[0].message") { value("1") }
            jsonPath("$[0].user_id") { value(alice.id) }
        }
    }

    @Test
    fun `slows down whoever floods the chat`() {
        val alice = createUser("alice")
        repeat(10) { post("/chat", alice, """{"message": "$it"}""").andExpect { status { isCreated() } } }
        post("/chat", alice, """{"message": "11"}""").andExpect { status { isTooManyRequests() } }
        post("/chat", createUser("bob"), """{"message": "Hi"}""").andExpect { status { isCreated() } }
    }

    @Test
    fun `users can change their name`() {
        val alice = createUser("alice")
        val _ = createUser("bob")

        fun rename(name: String) = post("/auth/change-username", alice, """{"username": "$name"}""")
        rename("BOB").andExpect { status { isConflict() } }
        rename("a b").andExpect { status { isBadRequest() } }
        rename("Alice").andExpect { status { isOk() } }
        rename("carol").andExpect {
            status { isOk() }
            jsonPath("$.username") { value("carol") }
        }

        fun login(name: String) = mvc.post("/auth/token") {
            contentType = MediaType.APPLICATION_FORM_URLENCODED
            param("username", name)
            param("password", PASSWORD)
        }
        login("alice").andExpect { status { isUnauthorized() } }
        login("carol").andExpect { status { isOk() } }
        // The old name is free again.
        post("/admin/users", createUser("admin", UserRole.ADMIN), """{"username": "ALICE"}""")
            .andExpect { status { isCreated() } }
    }

    @Test
    fun `admins see when and from where users were there`() {
        val alice = createUser("alice")
        val admin = createUser("admin", UserRole.ADMIN)
        get("/admin/users", admin).andExpect { jsonPath("$[0].last_seen_at") { value(null) } }
        val token = tokens.createAccessToken(alice)
        mvc.get("/auth/me") {
            with { it.apply { remoteAddr = "192.0.2.77" } }
            headers { setBearerAuth(token) }
        }.andExpect { status { isOk() } }
        assertNotNull(users.findById(alice.id).orElseThrow().lastSeenAt)
        get("/admin/connected-ips", admin).andExpect {
            jsonPath("$[?(@.ip_address == '192.0.2.77')].username") { value("alice") }
        }
    }
}
