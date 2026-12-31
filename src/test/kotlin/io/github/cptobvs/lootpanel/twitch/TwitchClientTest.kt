package io.github.cptobvs.lootpanel.twitch

import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import tools.jackson.databind.PropertyNamingStrategies
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TwitchClientTest {
    private fun clientWith(answer: String): TwitchClient {
        // As in application.yml
        val json = JsonMapper.builder().propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .addModule(KotlinModule.Builder().build()).build()
        val builder = RestClient.builder()
            .configureMessageConverters { it.withJsonConverter(JacksonJsonHttpMessageConverter(json)) }
        MockRestServiceServer.bindTo(builder).build().expect(requestTo("https://gql.twitch.tv/gql"))
            .andRespond(withSuccess(answer, MediaType.APPLICATION_JSON))
        return TwitchClient(builder)
    }

    @Test
    fun `tells live channels from others and leaves out unknown ones`() {
        val client = clientWith(
            """{"data": {"users": [{"login": "Mira", "stream": {"id": "1"}}, null, {"login": "fee", "stream": null}]}}""",
        )
        assertEquals(mapOf("mira" to true, "fee" to false), client.channels(listOf("mira", "gone", "fee")))
        assertFailsWith<RestClientException> { clientWith("""{"errors": []}""").channels(listOf("mira")) }
    }

    @Test
    fun `lists what a channel offers now`() {
        val rewards = """[{"title": "Song", "cost": 5000, "isEnabled": true}, {"title": "Hi", "cost": 200,
            "isEnabled": true}, {"title": "Old", "cost": 1, "isEnabled": false}]"""
        val client = clientWith(
            """{"data": {"user": {"login": "mira", "channel":
                {"communityPointsSettings": {"customRewards": $rewards}}}}}""",
        )
        assertEquals(listOf(ChannelReward("Hi", 200), ChannelReward("Song", 5000)), client.rewards("mira"))
        assertEquals(emptyList(), clientWith("""{"data": {"user": null}}""").rewards("gone"))
    }
}
