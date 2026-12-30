package io.github.cptobvs.lootpanel.game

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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AcidMineTest : IntegrationTest() {
    @Autowired private lateinit var coins: Coins

    @Autowired private lateinit var visits: AcidMineRepository

    @Autowired private lateinit var json: JsonMapper

    private lateinit var alice: User

    @BeforeEach
    fun createPlayer() {
        alice = createUser("alice")
    }

    private fun enter() = post("/casino/acid-mine", alice)

    private fun turn(stone: Int) = post("/casino/acid-mine/turn", alice, """{"stone": $stone}""")

    /** Acid is under the last three stones. */
    private fun prepare(enteredAt: Instant = Instant.now()) = visits.save(
        alice.id,
        json.writeValueAsString(AcidVisit(enteredAt, listOf(8, 6, 5, 4, 4, 3, 3, 2, 2, 0, 0, 0))),
    )

    @Test
    fun `pays those without coins and lets them in again later`() {
        val first = enter().andExpect { status { isOk() } }.andReturn().response.contentAsString
        assertEquals(List(12) { null }, JsonPath.read<List<Int?>>(first, "$.stones"))
        prepare()
        turn(0).andExpect {
            jsonPath("$.stones[0]") { value(8) }
            jsonPath("$.stones[9]") { value(null) }
            jsonPath("$.loot") { value(8) }
            jsonPath("$.over") { value(false) }
        }
        turn(0).andExpect { jsonPath("$.loot") { value(8) } }
        turn(1)
        assertEquals(0, coins.balance(alice.id))
        post("/casino/acid-mine/leave", alice).andExpect {
            jsonPath("$.stones[9]") { value(0) }
            jsonPath("$.opens_at") { exists() }
        }
        assertEquals(14, coins.balance(alice.id))
        post("/casino/acid-mine/leave", alice).andExpect { status { isConflict() } }
        turn(2).andExpect { status { isConflict() } }

        jdbc.sql("UPDATE users SET coins = 0").update()
        enter().andExpect { status { isConflict() } }
        prepare(Instant.now() - Duration.ofHours(1))
        // The old visit is still open.
        enter().andExpect { jsonPath("$.over") { value(false) } }
        turn(9).andExpect { jsonPath("$.loot") { value(5) } }
        assertEquals(5, coins.balance(alice.id))
        enter().andExpect { status { isOk() } }
        turn(12).andExpect { status { isBadRequest() } }
    }

    @Test
    fun `stays closed for those with coins`() {
        jdbc.sql("UPDATE users SET coins = ${AcidMine.LIMIT}").update()
        enter().andExpect { status { isConflict() } }
        get("/casino/acid-mine", alice).andExpect { jsonPath("$.stones.length()") { value(0) } }
        post("/casino/acid-mine/leave", alice).andExpect { status { isNotFound() } }
    }

    @Test
    fun `pays only once`() {
        enter()
        prepare()
        val codes = Executors.newFixedThreadPool(4).use { threads ->
            (1..4).map { threads.submit<Int> { turn(9).andReturn().response.status } }.map { it.get() }
        }
        assertEquals(1, codes.count { it == 200 })
        assertEquals(5, coins.balance(alice.id))
    }

    @Test
    fun `burns half of the loot and ends when only acid is left`() {
        val visit = AcidVisit(Instant.EPOCH, listOf(8, 7, 0))
        val rich = AcidMine.turn(visit, 0)
        assertFalse(AcidMine.isOver(rich))
        assertTrue(AcidMine.isOver(AcidMine.turn(rich, 1)))
        assertEquals(15, AcidMine.loot(AcidMine.turn(rich, 1)))
        assertEquals(7, AcidMine.loot(AcidMine.turn(AcidMine.turn(rich, 1), 2)))
    }
}
