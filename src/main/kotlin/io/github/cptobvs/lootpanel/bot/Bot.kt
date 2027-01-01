package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.docker.ContainerSpec
import io.github.cptobvs.lootpanel.instance.Instance
import org.springframework.stereotype.Component

/** How one type of bot is run. */
interface Bot {
    /** Name of the type in the API and the database. */
    val type: String

    val displayName: String
    val image: String

    /** All images that bots of this type may use. */
    val images: List<String> get() = listOf(image)

    fun imageOf(instance: Instance): String = image

    /** Whether to look for a newer image on each start. */
    val updatesOnStart: Boolean

    /** Address of the bot's web UI below its proxy path, or null if it has none. */
    val webUi: WebUi?

    /** Port that the panel talks to: the web UI or, for bots without one, their API. */
    val port: Int? get() = webUi?.containerPort

    /** Whether there is something to do that LootPanel does not do itself. */
    fun needsContainer(instance: Instance): Boolean = true

    /** Whether a running bot still works with files from an older version of LootPanel. */
    fun isOutdated(instance: Instance): Boolean = false

    /** Describe the container of the bot and the files that it needs. */
    fun prepare(instance: Instance): ContainerSpec
}

data class WebUi(val containerPort: Int, val query: String = "")

/** Finds the implementation for a type. */
@Component
class Bots(bots: List<Bot>) {
    val all: List<Bot> = bots.sortedBy(Bot::displayName)

    private val byType = all.associateBy(Bot::type)

    /** Null for types that an older or newer version of LootPanel has left in the database. */
    fun find(type: String): Bot? = byType[type]

    operator fun get(type: String): Bot = checkNotNull(find(type)) { "The bot type $type does not exist any more" }

    fun nameOf(instance: Instance): String =
        instance.name ?: instance.twitchUsername ?: find(instance.type)?.displayName ?: instance.type
}
