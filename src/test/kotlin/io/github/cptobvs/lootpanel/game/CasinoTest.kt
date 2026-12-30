package io.github.cptobvs.lootpanel.game

import com.jayway.jsonpath.JsonPath
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.coin.CoinEarnings
import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.instance.PointsSettings
import io.github.cptobvs.lootpanel.instance.TwitchActivation
import io.github.cptobvs.lootpanel.instance.TwitchActivations
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.web.MockHttpServletResponse
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val START = 200L

class CasinoTest : IntegrationTest() {
    @Autowired private lateinit var coins: Coins

    @Autowired private lateinit var activations: TwitchActivations

    @Autowired private lateinit var earnings: CoinEarnings

    private lateinit var alice: User
    private lateinit var bob: User
    private lateinit var admin: User

    @BeforeEach
    fun createPlayers() {
        alice = createUser("alice")
        bob = createUser("bob")
        admin = createUser("chief", UserRole.ADMIN)
        jdbc.sql("DELETE FROM shop_rewards").update()
        jdbc.sql("UPDATE users SET coins = $START").update()
    }

    private fun spin(bets: String) = post("/casino/roulette", alice, """{"bets": $bets}""")

    private fun rich(user: User) = coins.add(user.id, CoinSource.LOOT, 10_000)

    @Test
    fun `spins the wheel and keeps the books`() {
        val answer = spin("""[{"field": "red", "amount": 10}, {"field": "number", "pick": 7, "amount": 5}]""")
            .andExpect { status { isOk() } }.andReturn().response.contentAsString
        val number: Int = JsonPath.read(answer, "$.number")
        val won: Int = JsonPath.read(answer, "$.won")
        val red = if (Roulette.wins(RouletteField.RED, null, number)) 20 else 0
        assertEquals(red + if (number == 7) 180 else 0, won)
        assertEquals(START - 15 + won, coins.balance(alice.id))
        get("/casino", alice).andExpect {
            jsonPath("$.coins") { value(START - 15 + won) }
            jsonPath("$.changes[0].source") { value("roulette") }
            jsonPath("$.changes[0].amount") { value(won - 15) }
        }
    }

    @Test
    fun `rejects bets that make no sense or cost too much`() {
        val bad = listOf(
            "[]",
            """[{"field": "number", "amount": 1}]""",
            """[{"field": "red", "amount": 0}]""",
            """[{"field": "red", "amount": -5}]""",
            """[{"field": "red", "amount": 501}]""",
        )
        bad.forEach { spin(it).andExpect { status { is4xxClientError() } } }
        spin("""[{"field": "red", "amount": 201}]""").andExpect { status { isConflict() } }
        assertEquals(START, coins.balance(alice.id))
        spin("[]").andExpect { status { is4xxClientError() } }
        post("/casino/roulette", null, """{"bets": []}""").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `nobody can spend the same coins twice`() {
        val pool = Executors.newFixedThreadPool(8)
        val answers = pool.use { threads ->
            (1..8).map { threads.submit<MockHttpServletResponse> { deal(150).andReturn().response } }.map { it.get() }
        }
        // A blackjack ends the round at once and pays for another one.
        val won = answers.filter { it.status == 200 }.map { JsonPath.read<Int>(it.contentAsString, "$.won") }
        assertTrue(won.isNotEmpty())
        assertEquals(START - 150 * won.size + won.sum(), coins.balance(alice.id))
    }

    private fun deal(bet: Long) = post("/casino/blackjack", alice, """{"bet": $bet}""")

    @Test
    fun `hides the cards of the dealer and the deck`() {
        rich(alice)
        get("/casino", alice).andExpect { jsonPath("$.round") { value(null) } }
        post("/casino/blackjack/hit", alice).andExpect { status { isNotFound() } }
        // Some rounds are over at once.
        var answer = ""
        do {
            answer = deal(10).andExpect { status { isOk() } }.andReturn().response.contentAsString
        } while (JsonPath.read<String?>(answer, "$.result") != null)
        assertEquals(1, JsonPath.read<List<String>>(answer, "$.dealer").size)
        assertFalse("deck" in answer)
        deal(10).andExpect { status { isConflict() } }
        val before = coins.balance(alice.id)
        val end = post("/casino/blackjack/stand", alice).andReturn().response.contentAsString
        assertTrue(JsonPath.read<List<String>>(end, "$.dealer").size >= 2)
        assertEquals(before + JsonPath.read<Int>(end, "$.won"), coins.balance(alice.id))
        post("/casino/blackjack/double", alice).andExpect { status { isConflict() } }
    }

    @Test
    fun `pays more for bots that wait until it is worth it`() {
        fun bot(settings: PointsSettings) = instances.save(
            Instance(alice.id, "TwitchPointsMiner", null, "a", listOf("b"), emptyList(), settings, null, Instant.now())
                .apply { status = InstanceStatus.RUNNING },
        )
        bot(PointsSettings())
        earnings.payHour()
        assertEquals(START + 1, coins.balance(alice.id))
        val saving = bot(PointsSettings(liveOnly = true))
        saving.status = InstanceStatus.STOPPED
        saving.waitsForDrops = true
        instances.save(saving)
        earnings.payHour()
        assertEquals(START + 4, coins.balance(alice.id))
        assertEquals(START, coins.balance(bob.id))
    }

    @Test
    fun `pays for drops that nobody watches, but not for bots without a login`() {
        fun bot(type: String, settings: PointsSettings? = null) = instances.save(
            Instance(alice.id, type, null, "a", listOf("b"), emptyList(), settings, null, Instant.now())
                .apply { status = InstanceStatus.RUNNING },
        )
        activations.update(bot("TwitchPointsMiner", PointsSettings(liveOnly = true)), TwitchActivation("ABC123"))
        earnings.payHour()
        assertEquals(START, coins.balance(alice.id))

        val drops = bot("TwitchDropsMiner")
        val hour = Instant.now().truncatedTo(ChronoUnit.HOURS)
        val entries = listOf(hour - Duration.ofMinutes(5), hour - Duration.ofHours(3)).joinToString {
            """{"claimed_at": "$it", "game": "Rust", "campaign": "c", "drop_name": "Hat"}"""
        }
        val file = properties.instancesDir.resolve(drops.id).resolve("data/drop_history.json")
        file.parent.createDirectories()
        file.writeText("""{"entries": [$entries]}""")
        earnings.payHour()
        assertEquals(START + 1 + 20, coins.balance(alice.id))
    }

    private fun addReward(price: Int, vararg keys: String) = post(
        "/admin/shop/rewards",
        admin,
        """{"title": "Mushroom King", "note": "Steam", "price": $price,
            "items": [${keys.joinToString { "\"$it\"" }}]}""",
    ).andExpect { status { isCreated() } }

    private fun rewardId(user: User): String =
        JsonPath.read<List<String>>(get("/shop", user).andReturn().response.contentAsString, "$.rewards[*].id").single()

    @Test
    fun `sells every key once`() {
        addReward(150, "AAA", "BBB")
        val id = rewardId(alice)
        assertFalse("AAA" in get("/shop", alice).andReturn().response.contentAsString)
        assertFalse("AAA" in get("/admin/shop", admin).andReturn().response.contentAsString)

        fun buy(user: User, price: Int = 150) = post("/shop/rewards/$id/buy", user, """{"price": $price}""")
        buy(alice, price = 1).andExpect { status { isConflict() } }
        val first: String = JsonPath.read(
            buy(alice).andExpect { status { isCreated() } }.andReturn().response.contentAsString,
            "$.content",
        )
        buy(alice).andExpect { status { isConflict() } } // Only 50 coins left.
        val second: String = JsonPath.read(buy(bob).andReturn().response.contentAsString, "$.content")
        assertEquals(setOf("AAA", "BBB"), setOf(first, second))
        rich(bob)
        buy(bob).andExpect { status { isConflict() } }
        get("/shop", alice).andExpect {
            jsonPath("$.rewards.length()") { value(0) }
            jsonPath("$.purchases[0].content") { value(first) }
        }
        val purchase: String = JsonPath.read(
            get("/shop", alice).andReturn().response.contentAsString,
            "$.purchases[0].id",
        )
        post("/admin/shop/purchases/$purchase/refund", bob).andExpect { status { isForbidden() } }
        post("/admin/shop/purchases/$purchase/refund", admin).andExpect { status { isNoContent() } }
        post("/admin/shop/purchases/$purchase/refund", admin).andExpect { status { isConflict() } }
        assertEquals(START, coins.balance(alice.id))
    }

    @Test
    fun `users sell to each other after an admin has agreed`() {
        users.save(users.findById(alice.id).get().apply { discordWebhook = "https://discord.test/hook" })
        post("/shop/offers", alice, """{"title": "Star Ferry", "note": "", "price": 120, "content": "KEY"}""")
            .andExpect { status { isCreated() } }
        val id = rewardId(alice)
        get("/shop", bob).andExpect { jsonPath("$.rewards.length()") { value(0) } }
        post("/shop/rewards/$id/buy", bob, """{"price": 120}""").andExpect { status { isNotFound() } }
        delete("/shop/offers/$id", bob).andExpect { status { isNotFound() } }
        post("/admin/shop/rewards/$id/approve", admin).andExpect { status { isNoContent() } }
        post("/shop/rewards/$id/buy", alice, """{"price": 120}""").andExpect { status { isBadRequest() } }
        post("/shop/rewards/$id/buy", bob, """{"price": 120}""").andExpect {
            status { isCreated() }
            jsonPath("$.content") { value("KEY") }
        }
        assertEquals(START + 120, coins.balance(alice.id))
        assertEquals(START - 120, coins.balance(bob.id))
        eventually { assertContains(discord.messages.joinToString(), "Star Ferry") }
    }

    private fun buyCrown() = post("/shop/flairs", alice, """{"flair": "crown"}""")

    @Test
    fun `shows a bought picture next to the name`() {
        buyCrown().andExpect { status { isConflict() } }
        put("/shop/flair", alice, """{"flair": "crown"}""").andExpect { status { isBadRequest() } }
        rich(alice)
        buyCrown().andExpect { status { isNoContent() } }
        buyCrown().andExpect { status { isConflict() } }
        assertEquals(START + 10_000 - 2_500, coins.balance(alice.id))
        post("/chat", alice, """{"message": "Look"}""").andExpect { jsonPath("$.flair") { value("crown") } }
        get("/chat", bob).andExpect { jsonPath("$[0].flair") { value("crown") } }
        put("/shop/flair", alice, """{"flair": null}""").andExpect { status { isNoContent() } }
        get("/shop", alice).andExpect {
            jsonPath("$.wearing") { value(null) }
            jsonPath("$.flairs[?(@.flair == 'crown')].owned") { value(true) }
        }
    }
}
