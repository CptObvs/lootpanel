package io.github.cptobvs.lootpanel.proxy

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * The web UIs of the bots are third-party code. They need an address of their own, otherwise their scripts
 * could read the login of the panel.
 */
@ConfigurationProperties("app.bot-ui")
data class BotUiProperties(
    /** Public port of the web UIs, on the same host as the panel. Without one, they cannot be opened. */
    val port: Int?,
    /** How soon an open connection ends when its user may not use the bot any more. */
    val checkInterval: Duration,
)
