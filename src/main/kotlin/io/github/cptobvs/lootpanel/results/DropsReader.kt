package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.text
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import io.github.cptobvs.lootpanel.instance.Instance
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.DateTimeException
import java.time.Instant

data class ClaimedDrop(val game: String, val reward: String, val campaign: String, val claimedAt: Instant)

/** Reads which drops TwitchDropsMiner has claimed. */
@Component
class DropsReader(private val docker: DockerClient, private val json: JsonMapper) {
    /** The newest first. */
    fun read(instanceId: String): List<ClaimedDrop> = readHistory(instanceId)?.path("entries")
        ?.mapNotNull(::toDrop).orEmpty()
        .sortedByDescending(ClaimedDrop::claimedAt)

    private fun readHistory(instanceId: String): JsonNode? = try {
        docker.readDropHistory(Instance.containerName(instanceId))?.let(json::readTree)
    } catch (_: JacksonException) {
        null // The bot may be writing it right now.
    } catch (e: DockerException) {
        throw BadGatewayException("Docker reports an error: ${e.message}")
    }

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
}
