package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.ContainerSpec
import io.github.cptobvs.lootpanel.docker.Mount
import io.github.cptobvs.lootpanel.instance.BetStrategy
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.PointsSettings
import io.github.cptobvs.lootpanel.instance.StreamerPriority
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import kotlin.io.path.writeText

@Component
class TwitchPointsBot(
    private val files: BotFiles,
    private val json: JsonMapper,
    properties: AppProperties,
) : Bot {
    override val type = BotType.TWITCH_POINTS
    override val displayName = "Channel points miner"
    override val image = properties.bots.images.twitchPoints
    override val updatesOnStart = false
    override val webUi = null

    override fun prepare(instance: Instance): ContainerSpec {
        val cookies = files.createDirectory(instance.id, "cookies")
        val data = files.createDirectory(instance.id, BotFiles.DATA_DIRECTORY)
        val script = files.directory(instance.id).resolve("run.py")
        script.writeText(renderScript(instance))
        return ContainerSpec(
            name = instance.containerName,
            image = image,
            user = OWNER_OF_FOLDERS,
            environment = mapOf("PYTHONUNBUFFERED" to "1"),
            mounts = listOf(
                Mount(script, "$WORKING_DIRECTORY/run.py", readOnly = true),
                Mount(cookies, "$WORKING_DIRECTORY/cookies"),
                Mount(data, "$WORKING_DIRECTORY/data"),
            ),
        )
    }

    /** User input is written as JSON, whose strings, lists and numbers are plain data in Python, too. */
    fun renderScript(instance: Instance): String {
        val chosen = instance.pointsSettings ?: PointsSettings()
        val values = mapOf(
            "USERNAME" to json.writeValueAsString(instance.twitchUsername.orEmpty()),
            "STREAMERS" to json.writeValueAsString(instance.streamers),
            "PRIORITY" to chosen.priority.toPython(),
            "CLAIM_DROPS" to chosen.claimDrops.toPython(),
            "FOLLOW_RAIDS" to chosen.followRaids.toPython(),
            "CHAT" to if (chosen.joinChat) "ONLINE" else "NEVER",
            "PREDICTIONS" to chosen.predictions.toPython(),
            "BET_STRATEGY" to chosen.betStrategy.toPython(),
            "BET_PERCENT" to chosen.betPercent.toString(),
            "BET_MAX_POINTS" to chosen.betMaxPoints.toString(),
            "BET_MIN_BALANCE" to chosen.betMinBalance.toString(),
        )
        return values.entries.fold(TEMPLATE) { script, (name, value) -> script.replace("@$name@", value) }
    }

    private fun Boolean.toPython() = if (this) "True" else "False"

    private fun StreamerPriority.toPython() = when (this) {
        StreamerPriority.LIST_ORDER -> "ORDER"
        StreamerPriority.FEWEST_POINTS -> "POINTS_ASCENDING"
        StreamerPriority.MOST_POINTS -> "POINTS_DESCENDING"
    }

    private fun BetStrategy.toPython() = when (this) {
        BetStrategy.SMART -> "SMART"
        BetStrategy.MOST_VOTED -> "MOST_VOTED"
        BetStrategy.HIGH_ODDS -> "HIGH_ODDS"
        BetStrategy.TOP_BETTOR -> "SMART_MONEY"
    }

    private companion object {
        const val WORKING_DIRECTORY = "/usr/src/app"

        /** Root like the backend. Some images have their own user, who could not save the login. */
        const val OWNER_OF_FOLDERS = "0:0"
        val TEMPLATE = readBotResource("twitch-points.py")
    }
}
