package io.github.cptobvs.lootpanel.twitch

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.instance.TwitchActivation
import io.github.cptobvs.lootpanel.instance.TwitchActivations
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LiveScheduleTest : IntegrationTest() {
    @Autowired private lateinit var schedule: LiveSchedule

    @Autowired private lateinit var activations: TwitchActivations

    private fun assertStatus(bot: Instance, status: InstanceStatus) =
        eventually { assertEquals(status, reload(bot).status) }

    /** Running long enough for the schedule to stop it. */
    private fun settle() =
        jdbc.sql("UPDATE miner_instances SET last_started_at = now() - interval '1 hour'").update()

    private fun start(streamers: String): Instance {
        val user = createUser("alice")
        post(
            "/instances",
            user,
            """{"miner_type": "TwitchPointsMiner", "twitch_username": "alice", "streamers": $streamers}""",
        ).andExpect { status { isCreated() } }
        val bot = instances.findByUserIdOrderByCreatedAt(user.id).single()
        patch("/instances/${bot.id}", user, """{"points_settings": {"live_only": true}}""")
            .andExpect { status { isOk() } }
        post("/instances/${bot.id}/start", user)
        assertStatus(bot, InstanceStatus.RUNNING)
        return bot
    }

    private fun assertStaysRunning(bot: Instance) = assertEquals(InstanceStatus.RUNNING, reload(bot).status)

    @Test
    fun `keeps running as long as there is a reason`() {
        val bot = start("""["Mira", "jonas"]""")
        schedule.apply(emptyList())
        assertStaysRunning(bot) // It has just started.
        settle()

        activations.update(reload(bot), TwitchActivation("ABC123"))
        schedule.apply(emptyList())
        assertStaysRunning(bot) // Its owner has to log in.
        activations.update(reload(bot), null)

        schedule.apply(listOf("mira"))
        // A stream that breaks off may come back.
        schedule.apply(emptyList())
        assertStaysRunning(bot)
    }

    @Test
    fun `starts and stops with the streams`() {
        val bot = start("""["fee"]""")
        settle()
        schedule.apply(listOf("somebody"))
        assertStatus(bot, InstanceStatus.STOPPED)
        assertTrue(reload(bot).waitsForDrops)
        schedule.apply(listOf("fee"))
        assertStatus(bot, InstanceStatus.RUNNING)
    }
}
