package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.ContainerSpec
import io.github.cptobvs.lootpanel.docker.Mount
import io.github.cptobvs.lootpanel.docker.PublishedPort
import io.github.cptobvs.lootpanel.instance.Instance
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import kotlin.io.path.writeText

/** Lurkloot. It also collects Twitch drops, which is off, as there is another bot for them. */
@Component
class KickDropsBot(
    private val files: BotFiles,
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

    override fun prepare(instance: Instance): ContainerSpec {
        val data = files.createDirectory(instance.id, BotFiles.DATA_DIRECTORY)
        val config = files.directory(instance.id).resolve("config.json")
        config.writeText(json.writeValueAsString(config(instance.games)))
        return ContainerSpec(
            name = instance.containerName,
            image = image,
            command = listOf("serve", "--host", "0.0.0.0", "--config", CONFIG_PATH, "--state", "$DATA_PATH/$STATE"),
            environment = mapOf("LURKLOOT_SERVE_TOKEN" to keys.keyFor(instance.id)),
            mounts = listOf(Mount(config, CONFIG_PATH, readOnly = true), Mount(data, DATA_PATH)),
            publishedPort = PublishedPort(checkNotNull(instance.port), port),
        )
    }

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
