package io.github.cptobvs.lootpanel.mine

import com.jayway.jsonpath.JsonPath
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.user.User
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MineTest : IntegrationTest() {
    @Autowired private lateinit var coins: Coins

    @Autowired private lateinit var mines: MineRepository

    @Autowired private lateinit var json: JsonMapper

    private lateinit var alice: User

    @BeforeEach
    fun createPlayer() {
        alice = createUser("alice")
    }

    private fun dig(hits: Int) = post("/mine/dig", alice, """{"hits": $hits}""")

    private fun put(change: MineState.() -> MineState) {
        val now = Instant.now()
        dig(0).andExpect { status { isOk() } }
        val state = MineState(now, now, now + Duration.ofHours(1)).change()
        mines.save(alice.id, json.writeValueAsString(state), state.depth)
    }

    @Test
    fun `pays a coin for each chest up to a daily limit`() {
        put { copy(dugAt = Instant.now() - Duration.ofMinutes(1)) }
        dig(20).andExpect {
            status { isOk() }
            jsonPath("$.depth") { value(2) }
            jsonPath("$.coins_today") { value(1) }
            jsonPath("$.combo_hits") { value(0) }
        }
        assertEquals(1, coins.balance(alice.id))
        put { copy(helpers = mapOf(MineHelper.DRAGON to 50), settledAt = Instant.now() - Duration.ofHours(1)) }
        dig(0).andExpect {
            jsonPath("$.coins_today") { value(20) }
            jsonPath("$.away.chests") { exists() }
            jsonPath("$.best[0].username") { value("alice") }
        }
        assertEquals(20, coins.balance(alice.id))
    }

    @Test
    fun `nobody can spend the same gold twice`() {
        put { copy(gold = 20.0) }
        val pool = Executors.newFixedThreadPool(6)
        val codes = pool.use { threads ->
            (1..6).map {
                threads.submit<Int> {
                    post("/mine/helpers", alice, """{"helper": "mole", "count": 1}""").andReturn().response.status
                }
            }.map { it.get() }
        }
        assertEquals(1, codes.count { it == 200 })
        assertTrue(codes.all { it == 200 || it == 409 })
        post("/mine/tool", alice).andExpect { status { isConflict() } }
        post("/mine/helpers", alice, """{"helper": "mole", "count": 0}""").andExpect { status { isBadRequest() } }
        dig(-1).andExpect { status { isBadRequest() } }
        post("/mine/dig", null, """{"hits": 1}""").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `catches a drop once and only while it is there`() {
        post("/mine/drop", alice).andExpect { status { isConflict() } }
        put { copy(dropAt = Instant.now()) }
        val answer = post("/mine/drop", alice).andExpect { status { isOk() } }.andReturn().response.contentAsString
        assertEquals(25.0, JsonPath.read(answer, "$.gold"))
        assertTrue(JsonPath.read<Double>(answer, "$.drop_in_seconds") > 60)
        post("/mine/drop", alice).andExpect { status { isConflict() } }
        put { copy(dropAt = Instant.now() - Duration.ofMinutes(1)) }
        post("/mine/drop", alice).andExpect { status { isConflict() } }
    }

    @Test
    fun `moves on with stars and buys perks`() {
        post("/mine/move-on", alice).andExpect { status { isConflict() } }
        put { copy(depth = 26) }
        post("/mine/move-on", alice).andExpect {
            jsonPath("$.depth") { value(1) }
            jsonPath("$.stars") { value(4) }
        }
        repeat(2) { post("/mine/perks", alice, """{"perk": "night"}""").andExpect { status { isOk() } } }
        post("/mine/perks", alice, """{"perk": "night"}""").andExpect { status { isConflict() } }
        dig(0).andExpect {
            jsonPath("$.stars") { value(1) }
            jsonPath("$.stars_earned") { value(4) }
            jsonPath("$.best[0].depth") { value(26) }
        }
    }
}
