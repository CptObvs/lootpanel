package io.github.cptobvs.lootpanel.security

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import io.github.cptobvs.lootpanel.user.add
import org.junit.jupiter.api.Test
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.request.RequestPostProcessor
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import kotlin.io.path.exists
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AuthTest : IntegrationTest() {
    private fun login(username: String, password: String, address: String) = mvc.post("/auth/token") {
        contentType = MediaType.APPLICATION_FORM_URLENCODED
        param("username", username)
        param("password", password)
        with(RequestPostProcessor { it.apply { remoteAddr = address } })
    }

    @Test
    fun `logs in with a hash of the Python backend`() {
        val user = createUser("alice")
        // bcrypt.hashpw(b"correct horse", bcrypt.gensalt(4))
        jdbc.sql("UPDATE users SET password_hash = ? WHERE id = ?").params(PYTHON_HASH, user.id).update()

        login("alice", PASSWORD, "192.0.2.1").andExpect {
            status { isOk() }
            jsonPath("$.token_type") { value("bearer") }
            jsonPath("$.user_id") { value(user.id) }
        }
        login("alice", "wrong", "192.0.2.1").andExpect { status { isUnauthorized() } }
        login("nobody", PASSWORD, "192.0.2.1").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `limits login attempts per address`() {
        repeat(10) { login("nobody", "wrong", "192.0.2.2").andExpect { status { isUnauthorized() } } }
        login("nobody", "wrong", "192.0.2.2").andExpect { status { isTooManyRequests() } }
        login("nobody", "wrong", "192.0.2.3").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `an invite code registers one user`() {
        val admin = createUser("admin", UserRole.ADMIN)
        val response = post(
            "/codes/generate",
            admin,
            """{"expires_in_hours": 1}""",
        ).andReturn().response.contentAsString
        val code = JsonMapper().readTree(response).path("code").asString()

        post("/auth/register", null, """{"username": "ADMIN", "password": "$PASSWORD", "registration_code": "$code"}""")
            .andExpect { status { isConflict() } }
        post("/auth/register", null, """{"username": "bob", "password": "short", "registration_code": "$code"}""")
            .andExpect {
                status { isBadRequest() }
                jsonPath("$.detail") { value("password: must have 8 to 72 characters, special ones count twice") }
            }
        post("/auth/register", null, """{"username": "bob", "password": "$PASSWORD", "registration_code": "$code"}""")
            .andExpect { status { isCreated() } }
        post("/auth/register", null, """{"username": "eve", "password": "$PASSWORD", "registration_code": "$code"}""")
            .andExpect { status { isForbidden() } }

        assertNotNull(users.findByUsername("bob"))
        assertNull(users.findByUsername("eve"))
        get("/codes", admin).andExpect {
            jsonPath("$[0].used_by") { value("bob") }
            jsonPath("$[0].is_valid") { value(false) }
        }
    }

    @Test
    fun `the database refuses the same name in another spelling`() {
        createUser("Bob")
        assertFailsWith<DataIntegrityViolationException> { createUser("bob") }
        val error = assertFailsWith<ConflictException> { users.add(User("BOB", "hash", createdAt = Instant.now())) }
        assertEquals("Username is already taken", error.reason)
    }

    @Test
    fun `changing the password invalidates older tokens`() {
        val user = createUser("alice")
        val oldToken = tokens.createAccessToken(user)
        val passwordFile = properties.dataDir.resolve("initial-password.txt").apply { writeText("$PASSWORD\n") }

        post("/auth/change-password", user, """{"current_password": "wrong", "new_password": "new password"}""")
            .andExpect { status { isBadRequest() } }
        assertNotNull(tokens.verifyAccessToken(oldToken))

        val response = post(
            "/auth/change-password",
            user,
            """{"current_password": "$PASSWORD", "new_password": "new password"}""",
        ).andExpect { status { isOk() } }.andReturn().response.contentAsString
        assertNull(tokens.verifyAccessToken(oldToken))
        val newToken = JsonMapper().readTree(response).path("access_token").asString()
        assertEquals(user.id, tokens.verifyAccessToken(newToken)?.id)
        assertFalse(passwordFile.exists())
    }

    @Test
    fun `limits guesses of the current password`() {
        val user = createUser("alice")
        val guess = """{"current_password": "wrong", "new_password": "new password"}"""
        repeat(10) { post("/auth/change-password", user, guess).andExpect { status { isBadRequest() } } }
        post("/auth/change-password", user, guess).andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `refuses passwords that are too long for bcrypt`() {
        val body = """{"current_password": "$PASSWORD", "new_password": "${"ä".repeat(40)}"}"""
        post("/auth/change-password", createUser("alice"), body).andExpect { status { isBadRequest() } }
    }

    @Test
    fun `refuses requests that would fill the memory`() {
        post("/auth/register", null, "x".repeat(2_000_000)).andExpect { status { isContentTooLarge() } }
        call(HttpMethod.HEAD, "/events", createUser("alice")).andExpect { status { isForbidden() } }
    }

    @Test
    fun `tokens for a web UI open nothing else`() {
        val user = createUser("alice")
        val token = tokens.createUiToken(user.id, "one")

        assertNotNull(tokens.verifyUiToken(token, "one"))
        assertNull(tokens.verifyUiToken(token, "two"))
        assertNull(tokens.verifyAccessToken(token))
        assertNull(tokens.verifyUiToken(tokens.createAccessToken(user), "one"))

        val ticket = tokens.createUiTicket(user.id, "one")
        assertNotNull(tokens.verifyUiTicket(ticket, "one"))
        assertNull(tokens.verifyUiTicket(ticket, "two"))
        assertNull(tokens.verifyUiTicket(token, "one"))
        assertNull(tokens.verifyUiToken(ticket, "one"))
        assertNull(tokens.verifyAccessToken(ticket))
    }

    @Test
    fun `requires a login`() {
        for (path in listOf("/auth/me", "/instances", "/events", "/admin/users", "/codes")) {
            get(path, null).andExpect { status { isUnauthorized() } }
        }
        get("/admin/users", createUser("alice")).andExpect { status { isForbidden() } }
    }

    private companion object {
        const val PYTHON_HASH = "\$2b\$04\$T9VTF5nxG/Wb3kSRkIWmvej1tiMEpR9vK2t8s4REwQuGeK0RwSGY6"
    }
}
