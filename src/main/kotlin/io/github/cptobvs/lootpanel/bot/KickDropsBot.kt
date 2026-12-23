package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.BotFile
import io.github.cptobvs.lootpanel.docker.BotFolder
import io.github.cptobvs.lootpanel.docker.ContainerSpec
import io.github.cptobvs.lootpanel.docker.PublishedPort
import io.github.cptobvs.lootpanel.instance.Instance
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/** Lurkloot. It also collects Twitch drops, which is off, as there is another bot for them. */
@Component
class KickDropsBot(
    private val json: JsonMapper,
    private val keys: BotKeys,
    properties: AppProperties,
) : Bot {
    override val type = BotType.KICK_DROPS
    override val displayName = "Kick drops miner"
    override val image = properties.bots.images.kickDrops
    override val updatesOnStart = true
    override val webUi = null
    override val port = 8420

    override fun prepare(instance: Instance): ContainerSpec = ContainerSpec(
        name = instance.containerName,
        image = image,
        command = listOf("serve", "--host", "0.0.0.0", "--config", CONFIG_PATH, "--state", "$DATA_PATH/$STATE"),
        environment = buildMap {
            put("LURKLOOT_SERVE_TOKEN", this@KickDropsBot.keys.keyFor(instance.id))
            // Takes precedence over a login with the phone.
            instance.kickToken?.let { put("SA_KICK_SESSION_TOKEN", it) }
        },
        folders = listOf(BotFolder(BotFiles.DATA_DIRECTORY, DATA_PATH)),
        files = listOf(BotFile("config.json", CONFIG_PATH, json.writeValueAsString(config(instance.games)))),
        publishedPort = PublishedPort(checkNotNull(instance.port), port),
    )

    /** The chosen games in their order, or all of them. */
    private fun config(games: List<String>): Map<String, Any> {
        val categories = games.map { mapOf("id" to it, "name" to it) }
        val kick = mapOf(
            "enabled" to true,
            "categoryMode" to if (games.isEmpty()) "all" else "include",
            "categories" to categories,
            "favouriteCategories" to categories,
        )
        val platforms = mapOf("twitch" to mapOf("enabled" to false), "kick" to kick)
        return mapOf("authDir" to "$DATA_PATH/auth", "settings" to mapOf("platform" to platforms))
    }

    companion object {
        /** Name of the file in the data folder that has the current campaigns. */
        const val STATE = "state.json"
        private const val DATA_PATH = "/data"
        private const val CONFIG_PATH = "/config.json"
    }
}
