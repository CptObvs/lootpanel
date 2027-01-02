package io.github.cptobvs.lootpanel.results

import com.fasterxml.jackson.annotation.JsonIgnore
import io.github.cptobvs.lootpanel.bot.text
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.common.parseInstant
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import io.github.cptobvs.lootpanel.instance.Instance
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Instant

/** @property dropId the same for everybody who gets this drop, null for Kick */
data class ClaimedDrop(
    val game: String,
    val reward: String,
    val campaign: String,
    val claimedAt: Instant,
    @get:JsonIgnore val dropId: String? = null,
)

/** Reads which drops TwitchDropsMiner has claimed. */
@Component
class DropsReader(private val docker: DockerClient, private val json: JsonMapper) {
    /** The newest first. */
    fun read(instanceId: String): List<ClaimedDrop> = readHistory(instanceId)?.claimedDrops().orEmpty()
        .sortedByDescending(ClaimedDrop::claimedAt)

    private fun readHistory(instanceId: String): JsonNode? = try {
        docker.readDropHistory(Instance.containerName(instanceId))?.let(json::readTree)
    } catch (_: JacksonException) {
        null // The bot may be writing it right now.
    } catch (e: DockerException) {
        throw BadGatewayException("Docker reports an error: ${e.message}")
    }
}

/** The entries of a file in the format of TwitchDropsMiner, without broken ones. */
fun JsonNode.claimedDrops(): List<ClaimedDrop> = path("entries").mapNotNull(::toDrop)

private fun toDrop(entry: JsonNode): ClaimedDrop? {
    // The database does not take the character 0.
    fun clean(text: String) = text.replace("\u0000", "").take(MAX_LENGTH)
    val rewards = entry.path("benefits").mapNotNull { it.stringValueOpt().orElse(null) }
    val reward = rewards.joinToString().ifEmpty { entry.text("drop_name") } ?: return null
    return ClaimedDrop(
        game = clean(entry.text("game").orEmpty()),
        reward = clean(reward),
        campaign = clean(entry.text("campaign").orEmpty()),
        claimedAt = parseInstant(entry.text("claimed_at")) ?: return null,
        // The points miners tell "user#campaign#drop", the drops miner only the last part.
        dropId = entry.text("id")?.substringAfterLast('#')?.ifBlank { null }?.let(::clean),
    )
}

private const val MAX_LENGTH = 200
