package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.BotFile
import io.github.cptobvs.lootpanel.docker.BotFolder
import io.github.cptobvs.lootpanel.docker.ContainerSpec
import io.github.cptobvs.lootpanel.instance.BetStrategy
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.PointsSettings
import io.github.cptobvs.lootpanel.instance.StreamerPriority
import io.github.cptobvs.lootpanel.results.PointsGoalRepository
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

@Component
class TwitchPointsBot(
    private val json: JsonMapper,
    private val goals: PointsGoalRepository,
    properties: AppProperties,
) : Bot {
    override val type = BotType.TWITCH_POINTS
    override val displayName = "Channel points miner"
    override val image = properties.bots.images.twitchPoints
    override val updatesOnStart = false
    override val webUi = null

    override fun prepare(instance: Instance) = ContainerSpec(
        name = instance.containerName,
        image = image,
        environment = mapOf("PYTHONUNBUFFERED" to "1"),
        folders = listOf("cookies", BotFiles.DATA_DIRECTORY).map { BotFolder(it, "$WORKING_DIRECTORY/$it") },
        files = listOf(BotFile("run.py", "$WORKING_DIRECTORY/run.py", renderScript(instance))),
    )

    /** User input is written as JSON, whose strings, lists and numbers are plain data in Python, too. */
    fun renderScript(instance: Instance): String {
        val chosen = instance.pointsSettings ?: PointsSettings()
        val values = mapOf(
            "USERNAME" to json.writeValueAsString(instance.twitchUsername.orEmpty()),
            "STREAMERS" to json.writeValueAsString(instance.streamers),
            "GOALS" to json.writeValueAsString(goals.findAll(instance.id).mapValues { it.value.cost }),
            "PRIORITY" to chosen.priority.toPython(),
            "SUBSCRIBED" to if (chosen.subscribedFirst) "\"SUBSCRIBED\", " else "",
            "CLAIM_DROPS" to chosen.claimDrops.toPython(),
            "FOLLOW_RAIDS" to chosen.followRaids.toPython(),
            "CHAT" to if (chosen.joinChat) "ONLINE" else "NEVER",
            "COMMUNITY_GOALS" to chosen.communityGoals.toPython(),
            "PREDICTIONS" to chosen.predictions.toPython(),
            "BET_STRATEGY" to chosen.betStrategy.toPython(),
            "BET_PERCENT" to chosen.betPercent.toString(),
            "BET_MAX_POINTS" to chosen.betMaxPoints.toString(),
            "BET_MIN_BALANCE" to chosen.betMinBalance.toString(),
            "BET_MAX_USERS" to (chosen.betMaxUsers?.toString() ?: "None"),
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
        val TEMPLATE = readBotResource("twitch-points.py")
    }
}
