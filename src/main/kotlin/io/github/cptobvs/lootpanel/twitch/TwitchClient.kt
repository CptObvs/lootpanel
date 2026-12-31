package io.github.cptobvs.lootpanel.twitch

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body

/** Something that viewers can get for the points of a channel. */
data class ChannelReward(val title: String, val cost: Long)

/** By name in lower case, whether the channels are live. The missing ones do not exist, at least right now. */
typealias Channels = Map<String, Boolean>

/** Asks Twitch for what everyone can see there without a login. It throws a [RestClientException] without an answer. */
@Component
class TwitchClient(builder: RestClient.Builder) {
    private val http = builder.baseUrl("https://gql.twitch.tv/gql").defaultHeader("Client-Id", PUBLIC_CLIENT_ID).build()

    fun channels(names: List<String>): Channels = names.chunked(MAX_NAMES)
        .flatMap { ask(CHANNELS, "logins" to it).users ?: throw RestClientException("no list of users") }
        .filterNotNull()
        .associate { it.login.lowercase() to (it.stream != null) }

    /** The cheapest first. Empty if the channel has none or does not exist. */
    fun rewards(name: String): List<ChannelReward> =
        ask(REWARDS, "login" to name).user?.channel?.communityPointsSettings?.customRewards.orEmpty()
            .filter { it.isEnabled && it.cost > 0 }
            .map { ChannelReward(it.title, it.cost) }
            .sortedBy(ChannelReward::cost)

    private fun ask(query: String, variable: Pair<String, Any>): Data =
        http.post().body(mapOf("query" to query, "variables" to mapOf(variable))).retrieve().body<Answer>()?.data
            ?: throw RestClientException("no data")

    private data class Answer(val data: Data?)

    private data class Data(val users: List<User?>?, val user: User?)

    private data class User(val login: String, val stream: Stream?, val channel: Channel?)

    private data class Stream(val id: String)

    private data class Channel(
        @param:JsonProperty("communityPointsSettings") val communityPointsSettings: PointsSettings?,
    )

    private data class PointsSettings(
        @param:JsonProperty("customRewards") val customRewards: List<Reward>?,
    )

    private data class Reward(
        val title: String,
        val cost: Long,
        @param:JsonProperty("isEnabled") val isEnabled: Boolean,
    )

    private companion object {
        /** The one of twitch.tv itself, which every visitor sends. */
        const val PUBLIC_CLIENT_ID = "kimne78kx3ncx6brgo4mv6wki5h1ko"
        const val MAX_NAMES = 100
        const val CHANNELS = "query(\$logins: [String!]!) { users(logins: \$logins) { login stream { id } } }"
        const val REWARDS =
            "query(\$login: String!) { user(login: \$login) { login channel { communityPointsSettings " +
                "{ customRewards { title cost isEnabled } } } } }"
    }
}
