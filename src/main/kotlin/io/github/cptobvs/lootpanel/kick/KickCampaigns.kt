package io.github.cptobvs.lootpanel.kick

import io.github.cptobvs.lootpanel.bot.BotFiles
import io.github.cptobvs.lootpanel.bot.KickDropsBot
import io.github.cptobvs.lootpanel.bot.text
import org.springframework.stereotype.Component

data class KickCampaign(
    val name: String,
    val game: String,
    val isOpen: Boolean,
    val rewards: List<String>,
    /** The ids of the rewards once the bot has all of them, otherwise empty. */
    val collected: Set<String>,
)

/** Reads the campaigns that a Kick miner knows. */
@Component
class KickCampaigns(private val files: BotFiles) {
    fun read(instanceId: String): List<KickCampaign> =
        files.readJson(instanceId, KickDropsBot.STATE)?.path("campaigns")?.path("kick")?.mapNotNull {
            KickCampaign(
                name = it.text("name") ?: return@mapNotNull null,
                game = it.text("gameName").orEmpty(),
                isOpen = it.text("status") != "expired",
                rewards = it.path("rewards").mapNotNull { reward -> reward.text("name") },
                collected = if (it.text("status") == "completed") {
                    it.path("rewards").mapNotNullTo(mutableSetOf()) { reward -> reward.text("id") }
                } else {
                    emptySet()
                },
            )
        }.orEmpty()
}
