package io.github.cptobvs.lootpanel.docker

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.update.PanelComponent

/**
 * What the panel may ask Docker for: its own bots, with the images from the configuration.
 * The guard applies them to the backend, which has no access to Docker itself.
 */
class DockerRules(private val settings: AppProperties.Bots) {
    private val botImages = with(settings.images) { setOf(twitchDrops, kickDrops, twitchPoints, games) }
    private val panelImages = PanelComponent.entries.map { it.image }

    fun checkContainer(name: String) = check(CONTAINER.matches(name)) { "container $name" }

    fun checkBotImage(image: String) = check(image in botImages) { "image $image" }

    fun checkKnownImage(image: String) = check(image in botImages || image in panelImages) { "image $image" }

    fun checkSpec(spec: ContainerSpec) {
        checkContainer(spec.name)
        checkBotImage(spec.image)
        (spec.folders.map { it.name } + spec.files.map { it.name }).forEach {
            check(FILE_NAME.matches(it)) { "file name $it" }
        }
        (spec.folders.map { it.target } + spec.files.map { it.target } + spec.temporaryFolders).forEach {
            check(TARGET.matches(it) && ".." !in it) { "path $it" }
        }
        spec.environment.keys.forEach { check(VARIABLE.matches(it)) { "variable $it" } }
        spec.publishedPort?.let { check(it.hostPort in settings.firstPort..MAX_PORT) { "port ${it.hostPort}" } }
    }

    private fun check(isAllowed: Boolean, what: () -> String) {
        if (!isAllowed) throw DockerException("Not allowed: ${what()}")
    }

    private companion object {
        const val MAX_PORT = 65_535
        val CONTAINER = Regex("${Instance.CONTAINER_PREFIX}[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

        /** No separators, and neither "." nor "..". */
        val FILE_NAME = Regex("[a-z]+(\\.[a-z]+)?")

        /** No colon, which would add options to the mount. */
        val TARGET = Regex("(/[A-Za-z0-9._-]+)+")
        val VARIABLE = Regex("[A-Z][A-Z0-9_]*")
    }
}
