package io.github.cptobvs.lootpanel.steam

import io.github.cptobvs.lootpanel.bot.text
import io.github.cptobvs.lootpanel.cover.SteamCovers
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import tools.jackson.databind.JsonNode

/** Knows which games several people can play together over the internet. */
@Component
class SteamModes(private val covers: SteamCovers, builder: RestClient.Builder) {
    private val http = builder.baseUrl("https://store.steampowered.com").build()

    /** False if Steam does not know the game. Fails with a RestClientException if there is no answer. */
    fun isOnline(title: String): Boolean {
        val appId = covers.search(title) ?: return false
        val answer = http.get().uri("/api/appdetails?filters=basic,categories&appids={id}", appId).retrieve()
            .body<JsonNode>()?.path(appId)
        // This is how Steam answers when it is asked too often.
        if (answer?.path("success")?.isBoolean != true) throw RestClientException("Steam gives no details")
        val app = answer.path("data")
        return app.text("type") == "game" && app.path("categories").any { it.path("id").asInt(0) in ONLINE }
    }

    private companion object {
        /** "Online PvP" and "Online Co-op" */
        val ONLINE = setOf(36, 38)
    }
}
