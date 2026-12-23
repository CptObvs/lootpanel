package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotFiles
import io.github.cptobvs.lootpanel.bot.text
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import java.time.DateTimeException
import java.time.Instant

data class ClaimedDrop(val game: String, val reward: String, val campaign: String, val claimedAt: Instant)

/** Reads which drops TwitchDropsMiner has claimed. */
@Component
class DropsReader(private val files: BotFiles) {
    /** The newest first. */
    fun read(instanceId: String): List<ClaimedDrop> = files.readJson(instanceId, FILE)?.path("entries")
        ?.mapNotNull(::toDrop).orEmpty()
        .sortedByDescending(ClaimedDrop::claimedAt)

    private fun toDrop(entry: JsonNode): ClaimedDrop? {
        val rewards = entry.path("benefits").mapNotNull { it.stringValueOpt().orElse(null) }
        return ClaimedDrop(
            game = entry.text("game") ?: return null,
            reward = rewards.joinToString().ifEmpty { entry.text("drop_name").orEmpty() },
            campaign = entry.text("campaign").orEmpty(),
            claimedAt = entry.text("claimed_at")?.let(::parseTime) ?: return null,
        )
    }

    private fun parseTime(text: String): Instant? = try {
        Instant.parse(text)
    } catch (_: DateTimeException) {
        null
    }

    private companion object {
        const val FILE = "drop_history.json"
    }
}
