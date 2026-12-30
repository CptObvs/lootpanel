package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.BotFile
import io.github.cptobvs.lootpanel.docker.BotFolder
import io.github.cptobvs.lootpanel.docker.ContainerSpec
import io.github.cptobvs.lootpanel.docker.PublishedPort
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.KickSettings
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
        files = listOf(BotFile("config.json", CONFIG_PATH, json.writeValueAsString(config(instance)))),
        publishedPort = PublishedPort(checkNotNull(instance.port), port),
    )

    /** The chosen games in their order, all of them or all but the chosen ones. */
    private fun config(instance: Instance): Map<String, Any> {
        val games = instance.games.map { mapOf("id" to it, "name" to it) }
        val wanted = if (instance.skipGames) emptyList() else games
        val chosen = instance.kickSettings ?: KickSettings()
        val kick = mapOf(
            "enabled" to true,
            "categoryMode" to if (wanted.isEmpty()) "all" else "include",
            "categories" to wanted,
            "favouriteCategories" to wanted,
            "blockedCategories" to if (instance.skipGames) games else emptyList(),
            "unlinkedCampaigns" to chosen.unlinkedCampaigns.value,
            "rewardFilter" to mapOf("subscriptions" to if (chosen.skipSubscriptions) "skip" else "include"),
            "autoClaimChallenges" to chosen.claimChallenges,
        )
        val platforms = mapOf("twitch" to mapOf("enabled" to false), "kick" to kick)
        val settings = mapOf("priorityMode" to instance.dropsOrder.value, "platform" to platforms)
        return mapOf("authDir" to "$DATA_PATH/auth", "settings" to settings)
    }

    companion object {
        /** Name of the file in the data folder that has the current campaigns. */
        const val STATE = "state.json"
        private const val DATA_PATH = "/data"
        private const val CONFIG_PATH = "/config.json"
    }
}
