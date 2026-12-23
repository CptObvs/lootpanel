package io.github.cptobvs.lootpanel.docker

import io.github.cptobvs.lootpanel.config.AppProperties
import org.springframework.boot.WebApplicationType
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.jacksonMapperBuilder
import java.nio.file.Path

@Configuration
class DockerConfig {
    /** On a server through the guard, during development directly. */
    @Bean
    fun dockerClient(properties: AppProperties, json: JsonMapper): DockerClient =
        if (properties.guardSocket.isEmpty()) {
            CliDockerClient(properties, json)
        } else {
            GuardClient(Path.of(properties.guardSocket), jacksonMapperBuilder().build())
        }
}

/** The settings are all that the guard shares with the backend. */
@EnableConfigurationProperties(AppProperties::class)
private class GuardSettings

/** Runs in a container of its own, see compose.yaml. */
fun runGuard() {
    val context = SpringApplicationBuilder(GuardSettings::class.java).web(WebApplicationType.NONE).run()
    val properties = context.getBean(AppProperties::class.java)
    val json = jacksonMapperBuilder().build()
    GuardServer(Path.of(properties.guardSocket), CliDockerClient(properties, json), json).use {
        it.allow(BotFolders(properties.instancesDir).owner().uid)
        it.serve()
    }
}
