package io.github.cptobvs.lootpanel.accountrequest

import com.jayway.jsonpath.JsonPath
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.post
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AccountRequestTest : IntegrationTest() {
    @Autowired private lateinit var requests: AccountRequestRepository

    @Autowired private lateinit var service: AccountRequestService

    /** Each test comes from another address, because the number of requests is limited. */
    private fun ask(path: String, body: String, from: String) = mvc.post("/auth/$path") {
        with { it.apply { remoteAddr = from } }
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun login(name: String, password: String) = mvc.post("/auth/token") {
        with { it.apply { remoteAddr = "198.51.100.${name.hashCode().mod(250)}" } }
        contentType = MediaType.APPLICATION_FORM_URLENCODED
        param("username", name)
        param("password", password)
    }

    private fun approve(admin: User) = post(
        "/admin/users/requests/${requests.findAllByOrderByCreatedAt().first().id}/approve",
        admin,
    )

    @Test
    fun `admins let people in who have no invite code`() {
        val admin = createUser("admin", UserRole.ADMIN)
        users.save(users.findById(admin.id).orElseThrow().apply { discordWebhook = "https://discord.test/hook" })
        val body = """{"username": "alice", "password": "long enough", "note": " Friend of Bob "}"""
        ask("request-access", body, "192.0.2.1").andExpect { status { isNoContent() } }
        ask("request-access", body.replace("alice", "ALICE"), "192.0.2.1").andExpect { status { isConflict() } }
        ask("request-access", body.replace("alice", "admin"), "192.0.2.1").andExpect { status { isConflict() } }
        ask("request-access", body.replace("long enough", "short"), "192.0.2.1")
            .andExpect { status { isBadRequest() } }
        eventually { assertTrue(discord.messages.any { "alice would like" in it.toString() }) }

        login("alice", "long enough").andExpect { status { isForbidden() } }
        login("alice", "wrong password").andExpect { status { isUnauthorized() } }
        get("/admin/users/requests", createUser("eve")).andExpect { status { isForbidden() } }
        get("/admin/users/requests", admin).andExpect {
            jsonPath("$[0].type") { value("access") }
            jsonPath("$[0].note") { value("Friend of Bob") }
            jsonPath("$[0].password_hash") { doesNotExist() }
        }
        approve(admin).andExpect {
            status { isOk() }
            jsonPath("$.password") { value(null) }
        }
        login("alice", "long enough").andExpect { status { isOk() } }
        assertEquals(UserRole.USER, users.findByUsername("alice")!!.role)
        assertEquals(0, requests.count())
    }

    @Test
    fun `admins give out new passwords`() {
        val admin = createUser("admin", UserRole.ADMIN)
        createUser("alice").let { login(it.username, PASSWORD).andExpect { status { isOk() } } }
        ask("request-password", """{"username": "nobody", "note": "a@example.org"}""", "192.0.2.2")
            .andExpect { status { isNoContent() } }
        assertEquals(0, requests.count())
        ask("request-password", """{"username": "alice", "note": "a@example.org"}""", "192.0.2.2")
            .andExpect { status { isNoContent() } }
        login("alice", PASSWORD).andExpect { status { isOk() } }

        // In the wrong spelling and too often: only three of them stay open.
        repeat(4) {
            ask("request-password", """{"username": "ALICE", "note": "Me"}""", "192.0.2.4")
                .andExpect { status { isNoContent() } }
        }
        assertEquals(3, requests.count())

        val answer = approve(admin).andExpect { status { isOk() } }.andReturn().response.contentAsString
        login("alice", PASSWORD).andExpect { status { isUnauthorized() } }
        login("alice", JsonPath.read(answer, "$.password")).andExpect { status { isOk() } }
        assertEquals(0, requests.count())

        ask("request-password", """{"username": "admin", "note": "Me"}""", "192.0.2.4")
            .andExpect { status { isNoContent() } }
        approve(admin).andExpect { status { isConflict() } }
        approve(createUser("boss", UserRole.ADMIN)).andExpect { status { isOk() } }
    }

    @Test
    fun `requests can be rejected and do not pile up`() {
        val admin = createUser("admin", UserRole.ADMIN)

        fun body(name: String) = """{"username": "$name", "password": "long enough", "note": "Hi"}"""
        repeat(10) {
            ask("request-access", body("user$it"), "192.0.2.3").andExpect { status { isNoContent() } }
        }
        ask("request-access", body("user11"), "192.0.2.3").andExpect { status { isTooManyRequests() } }
        val first = requests.findAllByOrderByCreatedAt().first()
        delete("/admin/users/requests/${first.id}", admin).andExpect { status { isNoContent() } }
        delete("/admin/users/requests/${first.id}", admin).andExpect { status { isNotFound() } }
        login(first.username, "long enough").andExpect { status { isUnauthorized() } }

        jdbc.sql("UPDATE account_requests SET created_at = '2020-01-01 00:00:00+00' WHERE username = 'user5'").update()
        service.deleteOld()
        assertEquals(8, requests.count())
    }
}
