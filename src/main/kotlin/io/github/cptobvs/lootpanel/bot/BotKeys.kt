package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.security.JwtSecret
import org.springframework.stereotype.Component
import java.util.HexFormat
import javax.crypto.Mac

/** Keys that the panel uses to log in to the APIs of bots. */
@Component
class BotKeys(private val secret: JwtSecret) {
    /** Always the same for a bot, so it does not have to be stored. */
    fun keyFor(instanceId: String): String {
        val mac = Mac.getInstance(secret.key.algorithm).apply { init(secret.key) }
        return HexFormat.of().formatHex(mac.doFinal("bot:$instanceId".toByteArray()))
    }
}
