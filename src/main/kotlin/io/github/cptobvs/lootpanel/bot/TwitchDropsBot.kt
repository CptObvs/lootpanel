package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import org.springframework.stereotype.Component

@Component
class TwitchDropsBot(properties: AppProperties) : BrowserBot(properties.bots) {
    override val type = BotType.TWITCH_DROPS
    override val displayName = "Drops miner"
    override val image = settings.images.twitchDrops
    override val webUi = WebUi(containerPort = 8080)
    override val dataPath = "/app/data"

    /** Its own log, of which the console shows the same. */
    override val temporaryFolders = listOf("/app/logs")
}
