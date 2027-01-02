package io.github.cptobvs.lootpanel.event

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import io.github.cptobvs.lootpanel.user.toCurrentUser
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.web.MockHttpServletResponse
import java.time.Duration
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveEventTest : IntegrationTest() {
    @Autowired private lateinit var events: LiveEventService

    @Test
    fun `stops telling users who are blocked`() {
        val alice = createUser("alice")
        val admin = createUser("admin", UserRole.ADMIN)
        val stream = events.subscribe(alice.toCurrentUser())
        val received = MockHttpServletResponse()
        val listener = Thread.ofVirtual().start { stream.writeTo(received) }
        patch("/admin/users/${alice.id}/blocked", admin, """{"blocked": true}""").andExpect { status { isOk() } }
        assertTrue(listener.join(Duration.ofSeconds(5)))
        post("/chat", admin, """{"message": "Hi"}""").andExpect { status { isCreated() } }
        assertFalse("event: chat_message" in received.contentAsString)
    }

    private fun listen(user: User): MockHttpServletResponse {
        val received = MockHttpServletResponse()
        val stream = events.subscribe(user.toCurrentUser())
        Thread.ofVirtual().start { stream.writeTo(received) }
        return received
    }

    @Test
    fun `tells owners and admins about changes`() {
        val owner = createUser("alice")
        val ownerEvents = listen(owner)
        val adminEvents = listen(createUser("admin", UserRole.ADMIN))
        val strangerEvents = listen(createUser("eve"))

        post("/instances", owner, """{"miner_type": "TwitchDropsMiner"}""").andExpect { status { isCreated() } }
        val bot = instances.findAll().single()
        delete("/instances/${bot.id}", owner).andExpect { status { isNoContent() } }

        for (received in listOf(ownerEvents, adminEvents)) {
            eventually {
                assertContains(received.contentAsString, "event: instance_deleted\ndata: {\"id\":\"${bot.id}\"}\n\n")
            }
            assertContains(received.contentAsString, "event: instance\ndata: {\"id\":\"${bot.id}\"")
        }
        assertFalse("event: instance" in strangerEvents.contentAsString)

        post("/chat", owner, """{"message": "Hi"}""").andExpect { status { isCreated() } }
        eventually { assertContains(strangerEvents.contentAsString, "event: chat_message\ndata: {") }

        fun react() = post("/casino/reactions", owner, """{"game": "blackjack", "reaction": "heart"}""")
        repeat(12) { react().andExpect { status { isNoContent() } } }
        react().andExpect { status { isTooManyRequests() } }
        eventually { assertContains(strangerEvents.contentAsString, "event: table_reaction\ndata: {") }
    }

    @Test
    fun `shows who is online and passes on greetings`() {
        val (alice, bob, eve) = listOf("alice", "bob", "eve").map { createUser(it) }
        put("/leaderboard/visibility", eve, """{"visible": false}""").andExpect { status { isNoContent() } }
        val (toAlice, toBob) = listOf(alice, bob, eve).map(::listen)
        events.publishOnline()
        eventually { assertContains(toAlice.contentAsString, "\"username\":\"bob\"") }
        assertFalse("\"eve\"" in toAlice.contentAsString)

        fun cheer(user: User) = post("/online/${user.id}/cheers", alice, """{"reaction": "heart"}""")
        cheer(eve).andExpect { status { isNotFound() } }
        cheer(bob).andExpect { status { isNoContent() } }
        eventually { assertContains(toBob.contentAsString, "event: cheer\ndata: {\"user_id\":\"${alice.id}\"") }
        assertFalse("event: cheer" in toAlice.contentAsString)
        repeat(4) { cheer(bob).andExpect { status { isNoContent() } } }
        cheer(bob).andExpect { status { isTooManyRequests() } }
    }
}
