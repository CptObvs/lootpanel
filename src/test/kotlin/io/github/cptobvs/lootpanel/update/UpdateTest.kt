package io.github.cptobvs.lootpanel.update

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.docker.LocalImage
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.time.Instant
import kotlin.test.assertContains
import kotlin.test.assertEquals

class UpdateTest : IntegrationTest() {
    @MockitoBean private lateinit var github: GitHubClient

    @Autowired private lateinit var updates: UpdateServiceImpl

    private lateinit var admin: User
    private val image get() = properties.bots.images.twitchDrops

    @BeforeEach
    fun createAdmin() {
        admin = createUser("boss", UserRole.ADMIN)
    }

    private fun startBot(): Instance {
        post("/instances", admin, """{"miner_type": "TwitchDropsMiner"}""").andExpect { status { isCreated() } }
        val bot = instances.findAll().single()
        post("/instances/${bot.id}/start", admin).andExpect { status { isAccepted() } }
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }
        return bot
    }

    private fun expectUpdateAvailable(bot: Instance, expected: Boolean) {
        get("/instances/${bot.id}", admin).andExpect { jsonPath("$.update_available") { value(expected) } }
    }

    @Test
    fun `downloads new images, tells admins once and restarts outdated bots`() {
        call(HttpMethod.PUT, "/account/discord-webhook", admin, """{"url": "https://discord.com/api/webhooks/1/abc"}""")
        val bot = startBot()
        updates.checkRegularly()
        expectUpdateAvailable(bot, false)

        docker.published[image] = "second"
        updates.checkRegularly()
        expectUpdateAvailable(bot, true)
        get("/admin/updates", admin).andExpect {
            jsonPath("$.checking") { value(false) }
            jsonPath("$.images[?(@.miner_type == 'TwitchDropsMiner')].outdated_bots") { value(1) }
            jsonPath("$.images[?(@.miner_type == 'TwitchPointsMiner')].built_at") { value(null) }
        }
        eventually { assertContains(discord.messages.single(), "Drops miner") }
        updates.checkRegularly()

        post("/admin/updates/restart-bots", admin).andExpect { status { isAccepted() } }
        eventually { assertEquals("second", docker.states.getValue(bot.containerName).imageId) }
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }
        expectUpdateAvailable(bot, false)
        assertEquals(1, discord.messages.size)
    }

    @Test
    fun `shows an image that cannot be updated`() {
        startBot()
        docker.pullError = "registry is down"
        post("/admin/updates/check", admin).andExpect { status { isAccepted() } }
        eventually {
            get("/admin/updates", admin).andExpect {
                jsonPath("$.images[?(@.miner_type == 'TwitchDropsMiner')].error") { value("registry is down") }
            }
        }
    }

    @Test
    fun `lists new commits of LootPanel`() {
        val backend = PanelComponent.BACKEND
        docker.images[backend.image] = LocalImage("1", Instant.EPOCH, "abc")
        docker.images[PanelComponent.WEB_APP.image] = LocalImage("2", Instant.EPOCH, "def")
        given(github.commitsSince(backend.repository, "abc"))
            .willReturn(listOf(NewCommit("fed", "Better bots", Instant.EPOCH, "https://github.com/x")))
        given(github.commitsSince(PanelComponent.WEB_APP.repository, "def")).willThrow(GitHubException("no answer"))
        updates.checkRegularly()
        get("/admin/updates", admin).andExpect {
            jsonPath("$.components[0].commit") { value("abc") }
            jsonPath("$.components[0].new_commits[0].message") { value("Better bots") }
            jsonPath("$.components[1].error") { value("no answer") }
        }
    }

    @Test
    fun `only admins see updates and the system`() {
        val user = createUser("alice")
        listOf("/admin/updates", "/admin/system", "/admin/system/usage").forEach {
            get(it, user).andExpect { status { isForbidden() } }
        }
        startBot()
        get("/admin/system", admin).andExpect {
            jsonPath("$.bots_running") { value(1) }
            jsonPath("$.disk_free_bytes") { isNumber() }
        }
        get("/admin/system/usage", admin).andExpect { jsonPath("$[0].memory_bytes") { value(1024) } }
    }
}
