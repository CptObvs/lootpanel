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
import io.github.cptobvs.lootpanel.mine.MinePerk
import io.github.cptobvs.lootpanel.mine.MineState
import io.github.cptobvs.lootpanel.notification.DropsClaimed
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import org.hamcrest.Matchers.greaterThan
import org.hamcrest.Matchers.startsWith
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.web.servlet.ResultActionsDsl
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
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

    @Autowired private lateinit var json: JsonMapper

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
        jdbc.sql("DELETE FROM roulette_spins").update()
        jdbc.sql("DELETE FROM blackjack_round").update()
        jdbc.sql("UPDATE users SET coins = $START").update()
    }

    private fun bet(user: User, bets: String, ready: Boolean = false) =
        put("/casino/roulette/bets", user, """{"bets": $bets, "ready": $ready}""")

    private fun spin(bets: String): ResultActionsDsl {
        val placed = bet(alice, bets)
        return if (placed.andReturn().response.status == 200) bet(alice, bets, ready = true) else placed
    }

    private fun rich(user: User) = coins.add(user.id, CoinSource.LOOT, 10_000)

    @Test
    fun `spins the wheel and keeps the books`() {
        val answer = spin("""[{"field": "red", "amount": 10}, {"field": "number", "pick": 7, "amount": 5}]""")
            .andExpect { status { isOk() } }.andReturn().response.contentAsString
        val number: Int = JsonPath.read(answer, "$.last_spin.number")
        val won: Int = JsonPath.read(answer, "$.last_spin.results[0].won")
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
            """[{"field": "number", "amount": 1}]""",
            """[{"field": "red", "amount": 0}]""",
            """[{"field": "red", "amount": -5}]""",
            """[{"field": "red", "amount": 5001}]""",
        )
        bad.forEach { spin(it).andExpect { status { is4xxClientError() } } }
        spin("""[{"field": "red", "amount": 201}]""").andExpect { status { isConflict() } }
        assertEquals(START, coins.balance(alice.id))
        put("/casino/roulette/bets", null, """{"bets": [], "ready": true}""").andExpect { status { isUnauthorized() } }
        spin("[]").andExpect {
            status { isOk() }
            jsonPath("$.closes_in_ms") { value(null) }
        }
    }

    @Test
    fun `plays one round of roulette together`() {
        bet(alice, """[{"field": "red", "amount": 50}]""").andExpect {
            jsonPath("$.closes_in_ms") { value(greaterThan(50_000)) }
            jsonPath("$.players[0].username") { value("alice") }
        }
        assertEquals(START - 50, coins.balance(alice.id))
        // Changing the bets gives the old ones back.
        bet(alice, """[{"field": "red", "amount": 20}]""", ready = true)
        // Alone, so it was over at once.
        assertEquals(0, players().size)
        // Too late for that round, and nobody has asked for another one.
        val rest = coins.balance(alice.id)
        bet(alice, """[{"field": "red", "amount": 20}]""", ready = true).andExpect { status { isConflict() } }
        assertEquals(rest, coins.balance(alice.id))

        bet(alice, """[{"field": "red", "amount": 20}]""")
        bet(bob, """[{"field": "black", "amount": 30}]""")
        bet(bob, """[{"field": "black", "amount": 30}]""", ready = true).andExpect {
            jsonPath("$.players.length()") { value(2) }
            jsonPath("$.players[0].bets[0].field") { value("red") }
            jsonPath("$.players[1].ready") { value(true) }
        }
        val before = coins.balance(bob.id)
        bet(bob, "[]")
        assertEquals(before + 30, coins.balance(bob.id))
        bet(bob, """[{"field": "black", "amount": 30}]""")
        bet(bob, """[{"field": "black", "amount": 30}]""", ready = true)
        assertEquals(2, players().size)
        jdbc.sql("UPDATE roulette_bets SET placed_at = placed_at - INTERVAL '61' SECOND").update()
        eventually { assertEquals(0, players().size) }
        get("/casino/roulette", bob).andExpect {
            jsonPath("$.last_spin.results.length()") { value(2) }
            jsonPath("$.numbers.length()") { value(2) }
        }
    }

    private fun players(): List<Any> =
        JsonPath.read(get("/casino/roulette", bob).andReturn().response.contentAsString, "$.players")

    private fun deal(user: User, bet: Long) = post("/casino/blackjack", user, """{"bet": $bet}""")

    private fun move(user: User, move: String) = post("/casino/blackjack/$move", user)

    /** Blackjack with known cards. The next ones are a two and a three. */
    private fun seat(dealer: String, vararg hands: Pair<User, String>) {
        jdbc.sql("DELETE FROM blackjack_hands").update()
        jdbc.sql("DELETE FROM blackjack_round").update()
        val now = Instant.now().atOffset(ZoneOffset.UTC)
        hands.forEachIndexed { place, (user, cards) ->
            jdbc.sql(
                "INSERT INTO blackjack_hands (user_id, hand, bet, cards, done, placed_at) VALUES (?, 0, 10, ?, FALSE, ?)",
            )
                .params(user.id, cards, now.plusNanos(place * 1_000_000L)).update()
        }
        jdbc.sql("INSERT INTO blackjack_round (deck, dealer, moved_at) VALUES ('2C 3C', ?, ?)")
            .params(dealer, now).update()
    }

    @Test
    fun `nobody can spend the same coins twice`() {
        val answers = Executors.newFixedThreadPool(8).use { threads ->
            (1..8).map { threads.submit<MockHttpServletResponse> { deal(alice, 150).andReturn().response } }
                .map { it.get() }
        }
        // A blackjack ends the round at once and pays for another one.
        val rounds = answers.filter { it.status == 200 }
        val ended = rounds.map { it.contentAsString }.filter { JsonPath.read<List<Any>>(it, "$.players").isEmpty() }
        assertTrue(rounds.isNotEmpty())
        val won = ended.sumOf { JsonPath.read<Int>(it, "$.last_round.players[0].won") }
        assertEquals(START - 150 * rounds.size + won, coins.balance(alice.id))
    }

    @Test
    fun `plays one round of blackjack together`() {
        seat("KH 9H", alice to "KS QS", bob to "5S 6S")
        get("/casino/blackjack", admin).andExpect {
            jsonPath("$.dealer.length()") { value(1) }
            jsonPath("$.dealer[0]") { value("KH") }
            jsonPath("$.players.length()") { value(2) }
            jsonPath("$.ends_in_ms") { value(greaterThan(20_000)) }
        }
        // Too late for this round, but in time for the next one.
        val answer = deal(admin, 10).andExpect {
            jsonPath("$.players[2].cards.length()") { value(0) }
        }.andReturn().response.contentAsString
        assertFalse("2C" in answer || "9H" in answer)
        move(admin, "hit").andExpect { status { isNotFound() } }
        deal(alice, 10).andExpect { status { isConflict() } }

        move(alice, "stand").andExpect { jsonPath("$.players[0].done") { value(true) } }
        move(alice, "hit").andExpect { status { isConflict() } }
        // 13 is not enough, and doubling allows no other card.
        move(bob, "double").andExpect {
            jsonPath("$.last_round.dealer_total") { value(19) }
            jsonPath("$.last_round.players[0].result") { value("won") }
            jsonPath("$.last_round.players[1].bet") { value(20) }
            jsonPath("$.last_round.players[1].result") { value("lost") }
            jsonPath("$.players[0].username") { value("chief") }
            jsonPath("$.starts_in_ms") { value(greaterThan(5_000)) }
        }
        assertEquals(START + 20, coins.balance(alice.id))
        assertEquals(START - 10, coins.balance(bob.id))
        // Everybody who has played is back, so nobody waits any longer.
        deal(alice, 10)
        deal(bob, 10).andExpect { jsonPath("$.starts_in_ms") { value(null) } }
        assertEquals(START - 10, coins.balance(admin.id) - payouts(admin))
    }

    @Test
    fun `gives experience for what was bet, whether it has won or not`() {
        rich(alice)

        fun expect(xp: Int, staked: Int) = get("/casino", alice).andExpect {
            jsonPath("$.experience.staked_today") { value(staked) }
            jsonPath("$.experience.xp") { value(xp) }
        }
        expect(xp = 0, staked = 0)
        spin("""[{"field": "red", "amount": 60}, {"field": "black", "amount": 40}]""")
        expect(xp = 20, staked = 100).andExpect { jsonPath("$.experience.level.number") { value(1) } }
        // Without a limit, but the next coins bring less.
        spin("""[{"field": "red", "amount": 2400}]""")
        expect(xp = 100, staked = 2_500).andExpect { jsonPath("$.experience.level.number") { value(2) } }
        get("/leaderboard", alice).andExpect { jsonPath("$[0].total.xp_parts.casino") { value(100) } }
    }

    @Test
    fun `splits two equal cards into two hands`() {
        seat("KH 9H", alice to "8S 8H")
        move(alice, "split").andExpect {
            status { isOk() }
            jsonPath("$.players[0].cards[1]") { value("2C") }
            jsonPath("$.players[1].cards[1]") { value("3C") }
            jsonPath("$.players[1].hand") { value(1) }
        }
        assertEquals(START - 10, coins.balance(alice.id))
        move(alice, "split").andExpect { status { isConflict() } }
        // The first hand comes first.
        move(alice, "stand").andExpect {
            jsonPath("$.players[0].done") { value(true) }
            jsonPath("$.players[1].done") { value(false) }
        }
        move(alice, "stand").andExpect { jsonPath("$.last_round.players.length()") { value(2) } }
        assertEquals(START - 10, coins.balance(alice.id))

        seat("KH 9H", alice to "8S 9S")
        move(alice, "split").andExpect { status { isConflict() } }
    }

    @Test
    fun `a blackjack opens the pot only among several players`() {
        fun pot() = jdbc.sql("SELECT coins FROM blackjack_pot").query(Long::class.java).single()
        jdbc.sql("UPDATE blackjack_pot SET coins = 100").update()
        seat("KH 9H", bob to "KS 5S")
        move(bob, "stand").andExpect { jsonPath("$.pot") { value(101) } }
        seat("KH 9H", alice to "AS KS")
        goOnWithout(alice)
        assertEquals(101, pot())

        seat("KH 9H", alice to "AS KS", bob to "KS QS")
        jdbc.sql("UPDATE blackjack_hands SET done = TRUE WHERE user_id = ?").param(alice.id).update()
        move(bob, "stand").andExpect {
            jsonPath("$.last_round.players[0].pot") { value(50) }
            jsonPath("$.last_round.players[0].won") { value(75) }
            jsonPath("$.last_round.players[1].won") { value(70) }
            jsonPath("$.pot") { value(1) }
        }
    }

    /** Ends the round of somebody with nothing left to decide. */
    private fun goOnWithout(user: User) {
        val before = coins.balance(user.id)
        // Any change wakes up the table.
        deal(admin, 1)
        jdbc.sql("UPDATE blackjack_hands SET done = TRUE WHERE user_id = ?").param(user.id).update()
        eventually { assertEquals(before + 25, coins.balance(user.id)) }
    }

    /** Some rounds are over at once. */
    private fun payouts(user: User): Int = JsonPath.read<List<Int>>(
        get("/casino/blackjack", user).andReturn().response.contentAsString,
        "$.last_round.players[?(@.username == '${user.username}')].won",
    ).sum()

    @Test
    fun `goes on without those who do not answer`() {
        seat("KH 9H", alice to "KS QS")
        move(alice, "nothing").andExpect { status { is4xxClientError() } }
        jdbc.sql("UPDATE blackjack_round SET moved_at = moved_at - INTERVAL '31' SECOND").update()
        // Any change wakes up the table.
        deal(bob, 10)
        eventually { assertEquals(START + 20, coins.balance(alice.id)) }
        move(alice, "stand").andExpect { status { isNotFound() } }
        post("/casino/blackjack", null, """{"bet": 5}""").andExpect { status { isUnauthorized() } }
        deal(alice, 0).andExpect { status { isBadRequest() } }
    }

    @Test
    fun `pays more for bots that wait until it is worth it`() {
        fun bot(settings: PointsSettings) = instances.save(
            Instance(alice.id, "TwitchPointsMiner", null, "a", listOf("b"), emptyList(), settings, null, Instant.now())
                .apply { status = InstanceStatus.RUNNING },
        )
        bot(PointsSettings(liveOnly = false))
        earnings.payHour()
        assertEquals(START + 1, coins.balance(alice.id))
        val saving = bot(PointsSettings(liveOnly = true))
        saving.status = InstanceStatus.STOPPED
        saving.waitsForDrops = true
        instances.save(saving)
        earnings.payHour()
        assertEquals(START + 4, coins.balance(alice.id))
        assertEquals(START, coins.balance(bob.id))

        val now = Instant.now()
        val state = json.writeValueAsString(MineState(now, now, now, now, now, perks = mapOf(MinePerk.PARTNER to 2)))
        jdbc.sql("INSERT INTO mines (user_id, state, best_depth) VALUES (?, ?, 1)").params(alice.id, state).update()
        earnings.payHour()
        assertEquals(START + 7, coins.balance(alice.id))
        saving.pinned = true
        instances.save(saving)
        earnings.payHour()
        assertEquals(START + 12, coins.balance(alice.id))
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
        assertEquals(START + 2 + 20, coins.balance(alice.id))
        // The same drop, told by the watcher of the bot.
        earnings.onLoot(UserNotification(alice.id, DropsClaimed(listOf("Hat")), drops.id))
        assertEquals(START + 2 + 20, coins.balance(alice.id))
        earnings.onLoot(UserNotification(alice.id, DropsClaimed(listOf("Hat")), bot("KickDropsMiner").id))
        assertEquals(START + 2 + 40, coins.balance(alice.id))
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

    @Test
    fun `a key can be linked to the page of its game`() {
        fun offer(url: String) = post(
            "/shop/offers",
            alice,
            """{"title": "Star Ferry", "note": "", "price": 1, "content": "KEY", "url": "$url"}""",
        )
        listOf(
            "https://evil.example/app/1",
            "https://store.steampowered.com/app/1?next=https://evil.example",
            "javascript:alert(1)",
        ).forEach { offer(it).andExpect { status { isBadRequest() } } }
        offer("https://www.gog.com/game/star_ferry").andExpect {
            status { isCreated() }
            jsonPath("$.store") { value("gog") }
            jsonPath("$.url") { value("https://www.gog.com/game/star_ferry") }
            jsonPath("$.cover_url") { value(startsWith("/covers/")) }
        }
        get("/games/search?text=a", alice).andExpect { status { isBadRequest() } }
        get("/games/search?text=star", null).andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `sells things that help in the panel`() {
        fun buy(extra: String, message: String? = null) =
            post("/shop/extras", alice, """{"extra": "$extra", "message": ${message?.let { "\"$it\"" }}}""")
        rich(alice)
        val before = coins.balance(alice.id)
        buy("gold_vein").andExpect { status { isConflict() } } // No helpers yet.
        buy("megaphone").andExpect { status { isBadRequest() } }
        assertEquals(before, coins.balance(alice.id))
        buy("megaphone", "Look here").andExpect { status { isNoContent() } }
        get("/chat", bob).andExpect { jsonPath("$[0].loud") { value(true) } }

        val today = coins.today()
        for (day in 2L..4L) {
            jdbc.sql("INSERT INTO opened_chests (user_id, day, xp) VALUES (?, ?, 10)")
                .params(alice.id, today.minusDays(day)).update()
        }
        get("/leaderboard/chest", alice).andExpect { jsonPath("$.streak") { value(0) } }
        repeat(3) { buy("streak_shield").andExpect { status { isNoContent() } } }
        buy("streak_shield").andExpect { status { isConflict() } }
        get("/leaderboard/chest", alice).andExpect { jsonPath("$.streak") { value(4) } }
        post("/leaderboard/chest", alice).andExpect { jsonPath("$.streak") { value(5) } }
        get("/shop", alice).andExpect { jsonPath("$.extras[0].left") { value(2) } }
        assertEquals(before - 200 - 3 * 150, coins.balance(alice.id) - chestXp())

        // With today's chest open, a shield has nothing left to save.
        jdbc.sql("DELETE FROM opened_chests WHERE user_id = ? AND day = ?")
            .params(alice.id, today.minusDays(1)).update()
        get("/leaderboard/chest", alice).andExpect { jsonPath("$.streak") { value(1) } }
    }

    @Test
    fun `gives something free to each user once`() {
        post("/admin/shop/rewards", admin, """{"title": "Moosburg", "note": "", "price": 0, "items": ["A", "B"]}""")
            .andExpect { status { is2xxSuccessful() } }
        val id: String =
            JsonPath.read(get("/shop", bob).andReturn().response.contentAsString, "$.rewards[0].id")

        fun take(user: User) = post("/shop/rewards/$id/buy", user, """{"price": 0}""")
        take(alice).andExpect { status { isCreated() } }
        take(alice).andExpect { status { isConflict() } }
        take(bob).andExpect { status { isCreated() } }
    }

    private fun chestXp(): Int =
        JsonPath.read(get("/leaderboard/chest", alice).andReturn().response.contentAsString, "$.xp")

    @Test
    fun `admins give coins and names get a colour`() {
        val path = "/admin/users/${alice.id}/coins"
        post(path, bob, """{"amount": 500}""").andExpect { status { isForbidden() } }
        post(path, admin, """{"amount": -5}""").andExpect { status { isBadRequest() } }
        post("/admin/users/nobody/coins", admin, """{"amount": 5}""").andExpect { status { isNotFound() } }
        post(path, admin, """{"amount": 500}""").andExpect { status { isNoContent() } }
        assertEquals(START + 500, coins.balance(alice.id))

        put("/shop/name-color", alice, """{"color": "mint"}""").andExpect { status { isBadRequest() } }
        post("/shop/name-colors", alice, """{"color": "mint"}""").andExpect { status { isNoContent() } }
        post("/shop/name-colors", alice, """{"color": "mint"}""").andExpect { status { isConflict() } }
        assertEquals(START + 100, coins.balance(alice.id))
        post("/chat", alice, """{"message": "Hi"}""").andExpect { jsonPath("$.name_color") { value("mint") } }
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
