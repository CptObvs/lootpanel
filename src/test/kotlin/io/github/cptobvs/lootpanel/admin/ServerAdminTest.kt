package io.github.cptobvs.lootpanel.admin

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.backup.PostgresDump
import io.github.cptobvs.lootpanel.check.CheckServiceImpl
import io.github.cptobvs.lootpanel.docker.ContainerPhase
import io.github.cptobvs.lootpanel.docker.ContainerState
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.writeText
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerAdminTest : IntegrationTest() {
    @Autowired private lateinit var checks: CheckServiceImpl

    private lateinit var admin: User
    private val backups get() = properties.dataDir.resolve("backups")

    @OptIn(ExperimentalPathApi::class)
    @BeforeEach
    fun prepare() {
        admin = createUser("boss", UserRole.ADMIN)
        listOf(backups, properties.instancesDir).forEach { it.deleteRecursively() }
    }

    private fun createBots(count: Int): List<Instance> {
        repeat(count) {
            post("/instances", admin, """{"miner_type": "TwitchDropsMiner"}""").andExpect { status { isCreated() } }
        }
        return instances.findAll()
    }

    private fun awaitStatus(status: InstanceStatus) =
        eventually { assertTrue(instances.findAll().all { it.status == status }) }

    @Test
    fun `is closed to users`() {
        val user = createUser("alice")
        listOf("settings", "backups", "storage", "checks", "log").forEach {
            get("/admin/$it", user).andExpect { status { isForbidden() } }
        }
    }

    @Test
    fun `changes the settings and uses them`() {
        val settings = """{"max_bots_per_user": 1, "bot_memory_megabytes": %s, "bot_runtime_days": 7,
            "games_interval_hours": 3, "games_daily_at": null, "restart_outdated_bots": true, "backups_to_keep": 2, "country_lookup": false}"""
        put("/admin/settings", admin, settings.format(100)).andExpect { status { isBadRequest() } }
        put("/admin/settings", admin, settings.format(1024)).andExpect { status { isOk() } }
        get("/admin/settings", admin).andExpect { jsonPath("$.games_interval_hours") { value(3) } }

        val user = createUser("alice")
        post("/instances", user, """{"miner_type": "GamesClaimer"}""").andExpect { status { isCreated() } }
        post("/instances", user, """{"miner_type": "GamesClaimer"}""").andExpect { status { isBadRequest() } }
        val bot = instances.findAll().single()
        post("/instances/${bot.id}/start", user)
        eventually {
            val container = docker.specs.getValue(bot.containerName)
            assertEquals("3", container.environment["SCHEDULER_HOURS"])
            assertEquals(1024, container.memoryLimitBytes?.div(1024 * 1024))
        }
    }

    @Test
    fun `starts, restarts and stops all bots with different ports`() {
        val bots = createBots(4)
        post("/admin/bots/start", admin).andExpect { jsonPath("$.count") { value(4) } }
        awaitStatus(InstanceStatus.RUNNING)
        assertEquals(bots.size, instances.findAll().mapNotNull { it.port }.distinct().size)
        post("/admin/bots/restart", admin).andExpect { jsonPath("$.count") { value(4) } }
        awaitStatus(InstanceStatus.RUNNING)
        post("/admin/bots/stop", admin).andExpect { jsonPath("$.count") { value(4) } }
        awaitStatus(InstanceStatus.STOPPED)
    }

    @Test
    fun `creates, downloads, restores and deletes backups`() {
        post("/admin/backups", admin).andExpect { status { isCreated() } }
        val name = backups.listDirectoryEntries().single().name
        get("/admin/backups", admin).andExpect { jsonPath("$[0].name") { value(name) } }
        get("/admin/backups/$name/download", admin).andExpect { content { string("-- backup") } }
        get("/admin/backups/..%2Fjwt-secret/download", admin).andExpect { status { is4xxClientError() } }

        val restarts = dump.restarts
        createBots(2)
        post("/admin/bots/start", admin)
        val retrying = createBots(1).single { it.status == InstanceStatus.STOPPED }
        jdbc.sql(
            "UPDATE miner_instances SET retry_at = now() + interval '1 hour' WHERE id = ?",
        ).param(retrying.id).update()
        post("/admin/backups/$name/restore", admin).andExpect { status { isAccepted() } }
        assertNull(reload(retrying).retryAt)
        assertEquals(listOf(name), dump.restored)
        assertTrue(instances.findAll().all { it.status == InstanceStatus.STOPPED })
        assertTrue(docker.states.values.all { it.phase == ContainerPhase.STOPPED })
        assertEquals(restarts + 1, dump.restarts)

        delete("/admin/backups/$name", admin).andExpect { status { isNoContent() } }
        delete("/admin/backups/$name", admin).andExpect { status { isNotFound() } }
    }

    @Test
    fun `logs everyone out after a restore`() {
        val bot = createBots(1).single()
        jdbc.sql(
            "UPDATE miner_instances SET status = 'RUNNING', port = 5000, retry_at = now(), waits_for_drops = true",
        ).update()
        val token = tokens.createAccessToken(admin)
        assertNotNull(tokens.verifyAccessToken(token))
        PostgresDump.AFTER_RESTORE.forEach { jdbc.sql(it).update() }
        assertNull(tokens.verifyAccessToken(token))
        with(reload(bot)) {
            assertEquals(InstanceStatus.STOPPED, status)
            assertNull(port)
            assertFalse(startsByItself)
        }
    }

    @Test
    fun `keeps only the newest backups`() {
        backups.createDirectories()
        (1..9).forEach { backups.resolve("lootpanel-2020-01-0$it-043000.sql").writeText("") }
        post("/admin/backups", admin).andExpect { status { isCreated() } }
        val names = backups.listDirectoryEntries().map { it.name }.sorted()
        assertEquals(7, names.size)
        assertEquals("lootpanel-2020-01-04-043000.sql", names.first())
    }

    @Test
    fun `finds and sets aside only what deleted bots have left`() {
        val bot = createBots(1).single()
        val old = UUID.randomUUID().toString()
        listOf(bot.id, old, "notes").forEach {
            properties.instancesDir.resolve(it).createDirectories().resolve("file").writeText("12345")
        }
        listOf("miner-$old", "miner-of-someone-else", bot.containerName).forEach {
            docker.states[it] = ContainerState(it, ContainerPhase.STOPPED, 0, 0, "image")
        }
        get("/admin/storage", admin).andExpect {
            jsonPath("$.leftovers.length()") { value(1) }
            jsonPath("$.leftovers[0].size_bytes") { value(5) }
            jsonPath("$.bots[0].size_bytes") { value(5) }
        }
        post("/admin/storage/clean-up", admin).andExpect { status { isNoContent() } }
        assertFalse(properties.instancesDir.resolve(old).exists())
        assertTrue(properties.instancesDir.resolve(".removed/$old/file").exists())
        get("/admin/storage", admin).andExpect {
            jsonPath("$.leftovers.length()") { value(0) }
            jsonPath("$.set_aside_bytes") { value(5) }
        }
        assertTrue(properties.instancesDir.resolve(bot.id).exists())
        assertTrue(properties.instancesDir.resolve("notes").exists())
        assertEquals(setOf("miner-of-someone-else", bot.containerName), docker.states.keys.toSet())
    }

    @Test
    fun `checks everything and reports problems once`() {
        createUser("blocked", UserRole.ADMIN)
        listOf("boss", "blocked").forEach { name ->
            users.save(
                users.findByUsername(name)!!.apply {
                    discordWebhook = "https://discord.com/api/webhooks/1/a"
                    blocked = name == "blocked"
                },
            )
        }
        get("/admin/checks", admin).andExpect {
            jsonPath("$[?(@.id == 'docker')].level") { value("ok") }
            jsonPath("$[?(@.id == 'database')].level") { value("ok") }
            jsonPath("$[?(@.id == 'backup')].level") { value("warning") }
        }
        docker.daemonError = "Docker is gone"
        repeat(2) { checks.runRegularly() }
        eventually { assertContains(discord.messages.single(), "docker") }
        get("/admin/checks", admin).andExpect {
            jsonPath("$[0].id") { value("docker") }
            jsonPath("$[0].error") { value("Docker is gone") }
        }
    }

    @Test
    fun `shows who changed what`() {
        post("/admin/bots/stop", admin)
        get("/admin/log", admin).andExpect { jsonPath("$[0].message") { value("boss: POST /admin/bots/stop") } }
    }
}
