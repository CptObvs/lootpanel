package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.user.User
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SleepScheduleTest : IntegrationTest() {
    @Autowired private lateinit var schedule: SleepSchedule

    @Autowired private lateinit var monitor: InstanceMonitor

    @Autowired private lateinit var outlooks: DropsOutlooks

    private lateinit var user: User

    @BeforeEach
    fun setUp() {
        user = createUser("alice")
    }

    private fun start(bot: String): Instance {
        post("/instances", user, bot).andExpect { status { isCreated() } }
        val created = instances.findByUserIdOrderByCreatedAt(user.id).single()
        post("/instances/${created.id}/start", user)
        return created
    }

    private fun assertStatus(bot: Instance, status: InstanceStatus) =
        eventually { assertEquals(status, reload(bot).status) }

    private fun letPass(column: String, time: String) =
        jdbc.sql("UPDATE miner_instances SET $column = $column - interval '$time'").update()

    @Test
    fun `a games bot only needs its container for a search`() {
        val bot = start("""{"miner_type": "GamesClaimer", "stores": ["prime"]}""")
        // Otherwise the daily time may be within the hour that passes below.
        patch("/instances/${bot.id}", user, """{"claim_settings": {"interval_hours": 24}}""")
        assertStatus(bot, InstanceStatus.RUNNING)
        letPass("last_started_at", "1 hour")
        docker.output[bot.containerName] = listOf("INFO     Starting claiming runâ€¦ Prime Gaming")
        monitor.check()
        schedule.check()
        assertEquals(InstanceStatus.RUNNING, reload(bot).status)

        docker.output[bot.containerName] = docker.output.getValue(bot.containerName) + "INFO     Claiming run complete."
        monitor.check()
        schedule.check()
        eventually { assertTrue(reload(bot).isAsleep) }
        get("/instances/${bot.id}", user).andExpect {
            jsonPath("$.waits_for_drops") { value(true) }
            jsonPath("$.wakes_at") { isNotEmpty() }
        }
        schedule.check()
        assertTrue(reload(bot).isAsleep)
        letPass("last_started_at", "1 day")
        schedule.check()
        assertStatus(bot, InstanceStatus.RUNNING)
    }

    @Test
    fun `a games bot does not ask every day for a login that nobody gives`() {
        val bot = start("""{"miner_type": "GamesClaimer", "stores": ["prime"]}""")
        patch("/instances/${bot.id}", user, """{"claim_settings": {"interval_hours": 24}}""")
        assertStatus(bot, InstanceStatus.RUNNING)
        letPass("last_started_at", "1 hour")
        docker.output[bot.containerName] = listOf(
            "INFO     Starting claiming run… Prime Gaming",
            "INFO     [Prime] Open http://localhost:7080/ to finish manually (waiting 1800s).",
            "ERROR    [Prime] Skipped due to login failure.",
            "INFO     Claiming run complete.",
        )
        monitor.check()
        schedule.check()
        eventually { assertTrue(reload(bot).isAsleep) }
        letPass("last_started_at", "2 days")
        schedule.check()
        assertTrue(reload(bot).isAsleep)
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.store_logins[0].state") { value("missed") } }

        post("/instances/${bot.id}/stop", user).andExpect { status { is2xxSuccessful() } }
        post("/instances/${bot.id}/start", user).andExpect { status { is2xxSuccessful() } }
        assertStatus(bot, InstanceStatus.RUNNING)
        assertTrue(docker.specs.getValue(bot.containerName).environment.getValue("STORES").contains("prime"))
    }

    @Test
    fun `a games bot without a browser never has a container`() {
        val bot = start("""{"miner_type": "GamesClaimer", "stores": ["epic", "gog", "steam"]}""")
        eventually { assertTrue(reload(bot).isAsleep) }
        assertFalse(docker.specs.containsKey(bot.containerName))
        letPass("last_started_at", "9 days")
        schedule.check()
        assertTrue(reload(bot).isAsleep)
        // With another store there is something to do at once.
        patch("/instances/${bot.id}", user, """{"stores": ["epic", "prime"]}""").andExpect { status { isOk() } }
        schedule.check()
        assertStatus(bot, InstanceStatus.RUNNING)
    }

    @Test
    fun `a drops bot sleeps while there is nothing for its games`() {
        val bot = start("""{"miner_type": "TwitchDropsMiner"}""")
        assertStatus(bot, InstanceStatus.RUNNING)
        letPass("last_started_at", "1 hour")
        schedule.check()
        assertEquals(InstanceStatus.RUNNING, reload(bot).status)
        outlooks.update(reload(bot), DropsOutlook(listOf("Star Ferry"), emptyList()))
        schedule.check()
        eventually { assertTrue(reload(bot).isAsleep) }
        // The reason stays visible.
        get("/instances/${bot.id}", user).andExpect { jsonPath("$.drops_outlook.chosen[0]") { value("Star Ferry") } }
        letPass("last_stopped_at", "3 hours")
        schedule.check()
        assertStatus(bot, InstanceStatus.RUNNING)
    }
}
