package io.github.cptobvs.lootpanel

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.instance.ClaimSettings
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.leaderboard.GameModeRepository
import io.github.cptobvs.lootpanel.results.ClaimedGameRepository
import io.github.cptobvs.lootpanel.results.DailyPoints
import io.github.cptobvs.lootpanel.results.PointsHistoryRepository
import io.github.cptobvs.lootpanel.results.RedeemedCodeRepository
import io.github.cptobvs.lootpanel.security.AuthService
import io.github.cptobvs.lootpanel.store.StoreAccount
import io.github.cptobvs.lootpanel.store.StoreRepository
import io.github.cptobvs.lootpanel.twitch.ToldCampaignRepository
import io.github.cptobvs.lootpanel.user.Permission
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** All SQL also has to work with H2. */
@SpringBootTest(properties = ["app.data-dir=build/local-test", "app.bots.monitor-interval=1h"])
@ActiveProfiles("local")
class LocalProfileTest(
    @Autowired private val auth: AuthService,
    @Autowired private val instances: InstanceRepository,
    @Autowired private val points: PointsHistoryRepository,
    @Autowired private val games: ClaimedGameRepository,
    @Autowired private val codes: RedeemedCodeRepository,
    @Autowired private val accounts: StoreRepository,
    @Autowired private val campaigns: ToldCampaignRepository,
    @Autowired private val modes: GameModeRepository,
) {
    @Test
    fun `runs without a database server`() {
        val admin = auth.profile(auth.login("admin", "admin", "127.0.0.1").userId)
        assertContains(admin.permissions, Permission.MANAGE_SERVER)
        val stores = listOf(GameStore.EPIC, GameStore.STEAM)
        val bot = instances.save(
            Instance(admin.id, "GamesClaimer", null, null, emptyList(), stores, null, ClaimSettings(), Instant.now()),
        )
        assertEquals(stores, instances.findById(bot.id).orElseThrow().stores)

        val today = LocalDate.now()
        points.record(bot.id, "one", today.minusDays(1), 10)
        listOf<Long>(15, 15, 30).forEach { points.record(bot.id, "one", today, it) }
        assertEquals(listOf<Long>(0, 20), points.changesSince(bot.id, today.minusDays(1)).map { it.change }.sorted())
        assertContains(points.dailyByUser().getValue(admin.id), DailyPoints(today, 20, 20))
        assertTrue(games.add(bot.id, GameStore.EPIC, "Game"))
        assertFalse(games.add(bot.id, GameStore.EPIC, "Game"))
        repeat(2) { codes.add(bot.id, "ABC") }
        assertEquals(setOf("ABC"), codes.findAll(bot.id))
        accounts.save(StoreAccount(bot.id, GameStore.EPIC, "e1", "Alice", "DE", null, Instant.now()))
        assertEquals("Alice", accounts.find(bot.id, GameStore.EPIC)?.displayName)
        assertTrue(accounts.isTaken(GameStore.EPIC, "e1", "other"))
        val account = accounts.find(bot.id, GameStore.EPIC)!!
        assertTrue(accounts.addToldOffer(account, "o1"))
        assertFalse(accounts.addToldOffer(account, "o1"))
        assertTrue(campaigns.add(bot.id, "c1"))
        assertFalse(campaigns.add(bot.id, "c1"))
        repeat(2) { modes.add("game", isOnline = true) }
        assertEquals(mapOf("game" to true), modes.findAll())
    }
}
