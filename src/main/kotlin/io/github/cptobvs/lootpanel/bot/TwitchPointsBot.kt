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
    private val botFiles: BotFiles,
    properties: AppProperties,
) : Bot {
    override val type = BotType.TWITCH_POINTS
    override val displayName = "Channel points miner"
    override val image = properties.bots.images.twitchPoints
    private val lightImage = properties.bots.images.lightPoints
    override val images = listOf(image, lightImage)
    override val updatesOnStart = false
    override val webUi = null

    override fun imageOf(instance: Instance) = if (instance.isLightweight) lightImage else image

    override fun prepare(instance: Instance) = ContainerSpec(
        name = instance.containerName,
        image = imageOf(instance),
        environment = mapOf(
            "PYTHONUNBUFFERED" to "1",
            // It has a thread for nearly everything, and each would reserve memory of its own. Saves about a fifth.
            "MALLOC_ARENA_MAX" to "2",
        ),
        folders = listOf("cookies", BotFiles.DATA_DIRECTORY).map { BotFolder(it, "$WORKING_DIRECTORY/$it") },
        files = listOf(
            if (instance.isLightweight) {
                BotFile(CONFIG, "$WORKING_DIRECTORY/$CONFIG", renderConfig(instance))
            } else {
                BotFile(SCRIPT, "$WORKING_DIRECTORY/$SCRIPT", renderScript(instance))
            },
        ),
    )

    /** Only looks at what is the same for all bots. Changed settings have a hint of their own. */
    override fun isOutdated(instance: Instance): Boolean {
        if (instance.isLightweight) return false // Everything is in its image.
        val script = BotFiles.readLimited(botFiles.directory(instance.id).resolve(SCRIPT))?.decodeToString()
        return script != null && !FIXED_PARTS.all(script::contains)
    }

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

    /** For the lightweight miner, which reads it as the struct Config in bots/points/points.blood. */
    private fun renderConfig(instance: Instance): String {
        val chosen = instance.pointsSettings ?: PointsSettings()
        return json.writeValueAsString(
            mapOf(
                "username" to instance.twitchUsername.orEmpty(),
                "streamers" to instance.streamers.map(String::lowercase),
                "goals" to
                    goals.findAll(instance.id).entries.associate { (name, goal) -> name.lowercase() to goal.cost },
                "priority" to chosen.priority.value,
                "subscribed_first" to chosen.subscribedFirst,
                "claim_drops" to chosen.claimDrops,
                "follow_raids" to chosen.followRaids,
            ),
        )
    }

    private val Instance.isLightweight get() = pointsSettings?.lightweight == true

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
        const val SCRIPT = "run.py"
        const val CONFIG = "config.json"
        val TEMPLATE = readBotResource("twitch-points.py")
        val FIXED_PARTS = TEMPLATE.split(Regex("@[A-Z_]+@"))
    }
}
