package io.github.cptobvs.lootpanel.user

import com.jayway.jsonpath.JsonPath
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceStatus
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.post
import java.time.Instant
import java.util.concurrent.CompletableFuture
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UserAdminTest : IntegrationTest() {
    private lateinit var admin: User

    @BeforeEach
    fun createAdmin() {
        admin = createUser("admin", UserRole.ADMIN)
    }

    @Test
    fun `keeps the last admin`() {
        patch("/admin/users/${admin.id}/role", admin, """{"role": "user"}""").andExpect { status { isConflict() } }
        delete("/admin/users/${admin.id}", admin).andExpect { status { isConflict() } }

        val second = createUser("second")
        patch("/admin/users/${second.id}/role", admin, """{"role": "admin"}""").andExpect {
            status { isOk() }
            jsonPath("$.role") { value("admin") }
        }
        patch("/admin/users/${admin.id}/role", admin, """{"role": "user"}""").andExpect { status { isOk() } }
    }

    @Test
    fun `resetting a password logs the user out`() {
        val user = createUser("bob")
        val token = tokens.createAccessToken(user)
        post("/admin/users/${user.id}/reset-password", admin).andExpect {
            status { isOk() }
            jsonPath("$.password") { isNotEmpty() }
        }
        assertNull(tokens.verifyAccessToken(token))
    }

    @Test
    fun `deletes a user with bots and codes`() {
        val user = createUser("bob")
        post("/codes/generate", user, """{"expires_in_hours": 1}""").andExpect { status { isOk() } }
        val bot = Instance(user.id, BotType.TWITCH_DROPS, null, null, listOf(), listOf(), null, null, Instant.now())
        instances.save(bot)

        delete("/admin/users/${user.id}", admin).andExpect { status { isNoContent() } }
        assertFalse(users.existsById(user.id))
        assertEquals(0, instances.count())
        get("/codes", admin).andExpect { jsonPath("$[0].created_by_username") { value(null) } }
    }

    @Test
    fun `limits unused invite codes`() {
        val user = createUser("bob")
        patch("/admin/users/${user.id}/limits", admin, """{"max_invite_codes": 1, "max_bots": null}""").andExpect {
            status { isOk() }
        }
        post("/codes/generate", user, """{"expires_in_hours": 1}""").andExpect { status { isOk() } }
        post("/codes/generate", user, """{"expires_in_hours": 1}""").andExpect { status { isForbidden() } }
    }

    @Test
    fun `creates a user who can log in`() {
        val response = post("/admin/users", admin, """{"username": "carol"}""").andExpect { status { isCreated() } }
        val password = JsonPath.read<String>(response.andReturn().response.contentAsString, "$.password")
        login("carol", password).andExpect { status { isOk() } }
        post("/admin/users", admin, """{"username": "Carol"}""").andExpect { status { isConflict() } }
        post("/admin/users", admin, """{"username": "no spaces"}""").andExpect { status { isBadRequest() } }
    }

    @Test
    fun `blocks a user and stops the bots`() {
        val user = createUser("bob")
        post("/instances", user, """{"miner_type": "TwitchDropsMiner"}""").andExpect { status { isCreated() } }
        val bot = instances.findAll().single()
        post("/instances/${bot.id}/start", user).andExpect { status { isAccepted() } }
        eventually { assertEquals(InstanceStatus.RUNNING, reload(bot).status) }

        patch("/admin/users/${user.id}/blocked", admin, """{"blocked": true}""").andExpect {
            jsonPath("$.blocked") { value(true) }
        }
        get("/instances", user).andExpect { status { isUnauthorized() } }
        login("bob", PASSWORD).andExpect { status { isForbidden() } }
        eventually { assertEquals(InstanceStatus.STOPPED, reload(bot).status) }
        post("/admin/bots/start", admin).andExpect { jsonPath("$.count") { value(0) } }

        patch("/admin/users/${user.id}/blocked", admin, """{"blocked": false}""").andExpect { status { isOk() } }
        get("/instances", user).andExpect { status { isOk() } }
        patch("/admin/users/${admin.id}/blocked", admin, """{"blocked": true}""").andExpect { status { isConflict() } }
    }

    @Test
    fun `a blocked admin does not count as another admin`() {
        val other = createUser("other", UserRole.ADMIN)
        patch("/admin/users/${other.id}/blocked", admin, """{"blocked": true}""").andExpect { status { isOk() } }
        patch("/admin/users/${admin.id}/role", admin, """{"role": "user"}""").andExpect { status { isConflict() } }
    }

    @Test
    fun `two admins cannot demote each other at the same time`() {
        val other = createUser("other", UserRole.ADMIN)
        inParallel(
            { patch("/admin/users/${other.id}/role", admin, """{"role": "user"}""") },
            { patch("/admin/users/${admin.id}/role", other, """{"role": "user"}""") },
        )
        assertTrue(users.findByRoleInAndBlockedFalse(listOf(UserRole.ADMIN)).isNotEmpty())
    }

    @Test
    fun `gives a user an own limit for bots`() {
        val user = createUser("bob")
        val create = { post("/instances", user, """{"miner_type": "TwitchDropsMiner"}""") }
        patch("/admin/users/${user.id}/limits", admin, """{"max_invite_codes": 2, "max_bots": 1}""").andExpect {
            jsonPath("$.max_bots") { value(1) }
        }
        // All at once, as the limit has to hold for parallel requests as well.
        inParallel(create, create, create)
        assertEquals(1, instances.count())
        patch("/admin/users/${user.id}/limits", admin, """{"max_invite_codes": 2, "max_bots": null}""").andExpect {
            jsonPath("$.max_bots") { value(5) }
        }
        create().andExpect { status { isCreated() } }
    }

    private fun login(name: String, password: String) = mvc.post("/auth/token") {
        contentType = MediaType.APPLICATION_FORM_URLENCODED
        param("username", name)
        param("password", password)
    }

    private fun inParallel(vararg tasks: () -> Any) =
        tasks.map { CompletableFuture.supplyAsync(it) }.forEach { it.join() }
}
