package io.github.cptobvs.lootpanel

import io.github.cptobvs.lootpanel.docker.runGuard
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableAsync
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableAsync
@EnableScheduling
class LootPanelApplication

fun main(args: Array<String>) {
    if ("guard" in args) runGuard() else runApplication<LootPanelApplication>(*args)
}
