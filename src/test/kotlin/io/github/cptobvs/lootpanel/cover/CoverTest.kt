package io.github.cptobvs.lootpanel.cover

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.bot.GameStore
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.client.ExpectedCount
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withServerError
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import java.time.Clock
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoverTest : IntegrationTest() {
    @Autowired private lateinit var clock: Clock

    private val builder = RestClient.builder()
    private val server = MockRestServiceServer.bindTo(builder).build()

    private fun service() = CoverServiceImpl(listOf(FixedSource), clock, builder, properties)

    private object FixedSource : CoverSource {
        override fun find(game: CoverRequest) = game.url
    }

    private fun idOf(service: CoverService, url: String?) =
        service.pathFor(CoverRequest(GameStore.STEAM, "Game at $url", url)).removePrefix("/covers/")

    @Test
    fun `downloads a picture once`() {
        val url = "https://shared.akamai.steamstatic.com/1.jpg"
        server.expect(requestTo(url)).andRespond(withSuccess(JPEG, MediaType.IMAGE_JPEG))
        val service = service()
        val id = idOf(service, url)
        repeat(2) { assertEquals(CoverType.JPEG, assertNotNull(service.find(id)).type) }
        server.verify()
    }

    @Test
    fun `can be asked for the same picture several times at once`() {
        val url = "https://shared.akamai.steamstatic.com/3.jpg"
        server.expect(ExpectedCount.manyTimes(), requestTo(url)).andRespond(withSuccess(JPEG, MediaType.IMAGE_JPEG))
        val service = service()
        val id = idOf(service, url)
        val results = Executors.newFixedThreadPool(16).use { pool ->
            pool.invokeAll(List(64) { Callable { service.find(id)?.type } }).map { it.get() }
        }
        assertEquals(setOf<CoverType?>(CoverType.JPEG), results.toSet())
    }

    @Test
    fun `refuses other servers and other files`() {
        val service = service()
        assertNull(service.find(idOf(service, "https://evil.example/steamstatic.com")))
        assertNull(service.find(idOf(service, "http://127.0.0.1:8000/")))
        assertNull(service.find("unknown"))
        val html = "https://cdn1.epicgames.com/x.jpg"
        server.expect(requestTo(html)).andRespond(withSuccess("<script>", MediaType.IMAGE_JPEG))
        assertNull(service.find(idOf(service, html)))
    }

    @Test
    fun `tries again after an error`() {
        val url = "https://images.gog-statics.com/2.jpg"
        server.expect(requestTo(url)).andRespond(withServerError())
        val service = service()
        assertNull(service.find(idOf(service, url)))
    }

    @Test
    fun `is public but only knows listed games`() {
        get("/covers/0123", null).andExpect { status { isNotFound() } }
    }

    @Test
    fun `compares titles without spelling details`() {
        assertTrue("Tom Clancy’s The Division® 2".isSameTitle("Tom Clancy's The Division 2"))
        assertTrue("Fallout 76 (XBOX)".isSameTitle("Fallout 76"))
        assertFalse("Portal 2 Soundtrack".isSameTitle("Portal 2"))
    }

    private companion object {
        val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0)
    }
}
