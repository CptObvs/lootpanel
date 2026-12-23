package io.github.cptobvs.lootpanel.event

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.eventually
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRole
import io.github.cptobvs.lootpanel.user.toCurrentUser
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.web.MockHttpServletResponse
import kotlin.test.assertContains
import kotlin.test.assertFalse

class LiveEventTest : IntegrationTest() {
    @Autowired private lateinit var events: LiveEventService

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
        assertFalse("event:" in strangerEvents.contentAsString)
    }
}
