package io.github.cptobvs.lootpanel.mine

import com.jayway.jsonpath.JsonPath
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.coin.CoinSource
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
        val state = MineState(now, now, now + Duration.ofHours(1), now, now).change()
        mines.save(alice.id, json.writeValueAsString(state), state.depth)
    }

    @Test
    fun `brings coins every hour and rewards for depth`() {
        put { copy(dugAt = Instant.now() - Duration.ofMinutes(1)) }
        dig(20).andExpect {
            status { isOk() }
            jsonPath("$.depth") { value(2) }
            jsonPath("$.coins_per_hour") { value(4) }
            jsonPath("$.combo_hits") { value(0) }
        }
        assertEquals(0, coins.balance(alice.id))
        val hourAgo = Instant.now() - Duration.ofHours(1)
        put { copy(helpers = mapOf(MineHelper.DRAGON to 50), settledAt = hourAgo, coinsAt = hourAgo) }
        dig(0).andExpect {
            jsonPath("$.stats.bosses") { value(3) }
            jsonPath("$.away.coins") { value(4) }
            jsonPath("$.best[0].username") { value("alice") }
        }
        // 50 dragons also beat bosses for 10 each and reach the rewards at 10 and 30.
        assertEquals(434, coins.balance(alice.id))
        dig(0)
        assertEquals(434, coins.balance(alice.id))
        get("/shop", alice).andExpect {
            jsonPath("$.flairs[?(@.flair == 'pickaxe')].owned") { value(true) }
            jsonPath("$.flairs[?(@.flair == 'ufo')].owned") { value(false) }
            jsonPath("$.name_colors[?(@.color == 'ember')].owned") { value(true) }
            jsonPath("$.extras[?(@.extra == 'streak_shield')].left") { value(1) }
        }
        post("/shop/flairs", alice, """{"flair": "ufo"}""").andExpect { status { isBadRequest() } }
    }

    @Test
    fun `helpers learn for gold`() {
        val talent = """{"helper": "mole"}"""
        put { copy(gold = 350.0) }
        post("/mine/talents", alice, talent).andExpect { status { isConflict() } }
        put { copy(gold = 350.0, helpers = mapOf(MineHelper.MOLE to 1)) }
        post("/mine/talents", alice, talent).andExpect {
            status { isOk() }
            jsonPath("$.helpers[0].talent") { value(1) }
            jsonPath("$.helpers[0].talent_price") { value(3600.0) }
            jsonPath("$.next_team") { value(1) }
        }
        post("/mine/talents", alice, talent).andExpect { status { isConflict() } }
    }

    @Test
    fun `opens the chests of bosses and pays for goals once`() {
        post("/mine/chests", alice, """{"all": true}""").andExpect { status { isConflict() } }
        put { copy(stats = MineStats(bosses = 12)) }
        post("/mine/chests", alice, """{"all": false}""").andExpect { jsonPath("$.chests") { value(11) } }
        post("/mine/chests", alice, """{"all": true}""").andExpect { jsonPath("$.chests") { value(0) } }
        post("/mine/chests", alice, """{"all": true}""").andExpect { status { isConflict() } }

        val goal = """{"goal": "bosses"}"""
        post("/mine/goals", alice, goal).andExpect {
            status { isOk() }
            jsonPath("$.goals[1].step") { value(1) }
            jsonPath("$.goals[1].needed") { value(50) }
            jsonPath("$.coins") { value(25) }
        }
        post("/mine/goals", alice, goal).andExpect { status { isConflict() } }
        assertEquals(25, coins.balance(alice.id))
    }

    @Test
    fun `starts full steam once in a while`() {
        post("/mine/steam", alice).andExpect { status { isConflict() } }
        put { copy(helpers = mapOf(MineHelper.MOLE to 10), dugAt = Instant.now() - Duration.ofMinutes(1)) }
        post("/mine/steam", alice).andExpect {
            status { isOk() }
            jsonPath("$.steam.hits") { value(50) }
            jsonPath("$.steam.gold") { value(24.0) }
        }
        post("/mine/steam", alice).andExpect { status { isConflict() } }
        dig(20).andExpect { jsonPath("$.steam.hits") { value(30) } }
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
        assertEquals(10, coins.balance(alice.id))
        assertTrue(JsonPath.read<Double>(answer, "$.drop_in_seconds") > 60)
        post("/mine/drop", alice).andExpect { status { isConflict() } }
        put { copy(dropAt = Instant.now() - Duration.ofMinutes(1)) }
        post("/mine/drop", alice).andExpect { status { isConflict() } }
    }

    @Test
    fun `everybody digs in the shared shaft and is rewarded for a layer`() {
        jdbc.sql("UPDATE shared_shaft SET layer = 1, metres = 0").update()
        val bob = createUser("bob")
        listOf(alice, bob).forEach { coins.add(it.id, CoinSource.GIFT, 100) }

        fun pay(user: User, amount: Int) = post("/mine/shared", user, """{"coins": $amount}""")
        pay(alice, 0).andExpect { status { isBadRequest() } }
        pay(alice, 101).andExpect { status { isConflict() } }
        pay(alice, 60).andExpect {
            jsonPath("$.shared.metres") { value(60) }
            jsonPath("$.shared.goal") { value(100) }
            jsonPath("$.coins") { value(40) }
        }
        // 10 metres are left for the next layer.
        pay(bob, 50).andExpect {
            jsonPath("$.shared.layer") { value(2) }
            jsonPath("$.shared.metres") { value(10) }
            jsonPath("$.shared.goal") { value(200) }
            jsonPath("$.shared.helpers.length()") { value(1) }
        }
        dig(0).andExpect {
            jsonPath("$.shared.finished") { value(1) }
            jsonPath("$.shared.own") { value(0) }
            jsonPath("$.stars") { value(1) }
            jsonPath("$.coins") { value(65) }
        }
        dig(0).andExpect {
            jsonPath("$.shared.finished") { value(0) }
            jsonPath("$.coins") { value(65) }
        }
        // Everything that breaks is a metre, too.
        put { copy(dugAt = Instant.now() - Duration.ofMinutes(1)) }
        dig(20).andExpect { jsonPath("$.shared.metres") { value(11) } }
        // While somebody else hits as well, it is two.
        post("/mine/dig", bob, """{"hits": 1}""").andExpect { jsonPath("$.shared.others") { value(1) } }
        put { copy(dugAt = Instant.now() - Duration.ofMinutes(1)) }
        val before = jdbc.sql("SELECT metres FROM shared_shaft").query(Long::class.java).single()
        dig(20).andExpect { jsonPath("$.shared.others") { value(1) } }
        val dug = jdbc.sql("SELECT metres FROM shared_shaft").query(Long::class.java).single() - before
        assertTrue(dug > 0 && dug % 2 == 0L, "$dug")
    }

    @Test
    fun `moves on with stars and buys perks`() {
        post("/mine/move-on", alice).andExpect { status { isConflict() } }
        put { copy(depth = 23, record = 22) }
        post("/mine/move-on", alice).andExpect {
            jsonPath("$.depth") { value(1) }
            jsonPath("$.stars") { value(4) }
        }
        post("/mine/perks", alice, """{"perk": "night"}""").andExpect { status { isConflict() } }
        repeat(2) { post("/mine/perks", alice, """{"perk": "training"}""").andExpect { status { isOk() } } }
        post("/mine/perks", alice, """{"perk": "training"}""").andExpect { status { isConflict() } }
        dig(0).andExpect {
            jsonPath("$.stars") { value(1) }
            jsonPath("$.stars_earned") { value(4) }
            jsonPath("$.best[0].depth") { value(23) }
        }
    }
}
