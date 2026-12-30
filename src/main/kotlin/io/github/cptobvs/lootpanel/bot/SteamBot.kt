package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.BotFile
import io.github.cptobvs.lootpanel.docker.BotFolder
import io.github.cptobvs.lootpanel.docker.ContainerSpec
import io.github.cptobvs.lootpanel.docker.PublishedPort
import io.github.cptobvs.lootpanel.instance.FarmingOrder
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.SteamSettings
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/**
 * ArchiSteamFarm. It only collects trading cards: trades, gifts, its Steam group and its public list are off.
 * The password never gets here, as the login works with the Steam app.
 */
@Component
class SteamBot(
    private val json: JsonMapper,
    private val keys: BotKeys,
    properties: AppProperties,
) : Bot {
    override val type = BotType.STEAM
    override val displayName = "Steam card farmer"
    override val image = properties.bots.images.steam
    override val updatesOnStart = true
    override val webUi = null
    override val port = 1242

    override fun prepare(instance: Instance): ContainerSpec {
        val key = keys.keyFor(instance.id)
        return ContainerSpec(
            name = instance.containerName,
            image = image,
            command = listOf(
                "--no-config-migrate",
                "--no-config-watch",
                // Guessing the PIN of Steam Families takes a lot of computing time.
                "--no-steam-parental-generation",
                // Otherwise it refuses to work after five quick restarts. The monitor already takes care of crashes.
                "--ignore-unsupported-environment",
            ),
            environment = mapOf(
                "ASF_PATH" to HOME,
                // Not the key of the API, because that one is in the bot's folder, next to the login it encrypts.
                "ASF_CRYPTKEY" to keys.keyFor("${instance.id}:login"),
            ),
            folders = listOf(BotFolder(BotFiles.DATA_DIRECTORY, CONFIG)),
            files = listOf(
                BotFile("general.json", "$CONFIG/ASF.json", json.writeValueAsString(general(key))),
                BotFile("network.json", "$CONFIG/IPC.config", json.writeValueAsString(network())),
                BotFile("account.json", "$CONFIG/$ACCOUNT.json", json.writeValueAsString(account(instance))),
            ),
            // The first one has the log. The image declares the others as volumes, which would pile up.
            temporaryFolders = listOf(HOME, "/app/config", "/app/logs"),
            publishedPort = PublishedPort(checkNotNull(instance.port), port),
        )
    }

    private fun general(key: String) = mapOf(
        // Only then it offers the login with the app.
        "Headless" to false,
        // Its start script searches the file for this text and only then reacts to a stop.
        "LootPanel" to mapOf("Headless" to true),
        "IPCPassword" to key,
        "UpdateChannel" to 0,
        "UpdatePeriod" to 0,
        "FilterBadBots" to false,
        // The panel reads the output.
        "CurrentCulture" to "en-US",
    )

    private fun network() =
        mapOf("Kestrel" to mapOf("Endpoints" to mapOf("HTTP" to mapOf("Url" to "http://*:$port"))))

    private fun account(instance: Instance): Map<String, Any?> {
        val settings = instance.steamSettings ?: SteamSettings()
        return mapOf(
            "Enabled" to true,
            "SteamLogin" to instance.steamLogin,
            // Encrypts the stored login with the key from the environment.
            "PasswordFormat" to 1,
            "OnlineStatus" to if (settings.showOnline) 1 else 0,
            "FarmingPreferences" to
                (if (settings.skipRefundable) SKIP_REFUNDABLE else 0) +
                (if (settings.skipUnplayed) SKIP_UNPLAYED else 0),
            "FarmingOrders" to listOf(orderOf(settings.farmingOrder)),
            "CustomGamePlayedWhileFarming" to settings.statusText,
            "HoursUntilCardDrops" to if (settings.cardsAtOnce) 0 else HOURS_UNTIL_DROPS,
            "RemoteCommunication" to 0,
            "TradingPreferences" to 0,
            "TradeCheckPeriod" to 0,
            "BotBehaviour" to IGNORE_TRADES,
        )
    }

    private fun orderOf(order: FarmingOrder) = when (order) {
        FarmingOrder.FEWEST_CARDS -> 3
        FarmingOrder.MOST_CARDS -> 4
        FarmingOrder.LEAST_PLAYED -> 5
        FarmingOrder.MOST_PLAYED -> 6
    }

    companion object {
        /** Name of the only account within the bot. */
        const val ACCOUNT = "steam"
        private const val HOME = "/data"
        private const val CONFIG = "$HOME/config"
        private const val SKIP_REFUNDABLE = 16
        private const val SKIP_UNPLAYED = 32
        private const val IGNORE_TRADES = 64
        private const val HOURS_UNTIL_DROPS = 3
    }
}
