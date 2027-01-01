package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.instance.ClaimSettings
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.WakeTimes
import io.github.cptobvs.lootpanel.store.BrowserStores
import org.springframework.stereotype.Component
import java.time.Duration

/**
 * Claims paid games while they are free to keep. Free-Games-Claimer-Remaster does it at the stores that need a browser,
 * LootPanel at the others.
 */
@Component
class GamesBot(
    properties: AppProperties,
    private val wakeTimes: WakeTimes,
    private val browserStores: BrowserStores,
) : BrowserBot(properties.bots) {
    override val type = BotType.GAMES
    override val displayName = "Games Claimer"
    override val image = settings.images.games
    override val webUi = WebUi(containerPort = 7080, query = "?autoconnect=true&resize=scale")
    override val dataPath = "/fgc/data"

    override fun environment(instance: Instance) = buildMap {
        val wanted = instance.claimSettings ?: ClaimSettings()
        put("STORES", browserStores[instance].joinToString(",", transform = GameStore::value))
        put("RUN_ON_STARTUP", "true")
        // LootPanel stops the bot after each run. Only in case it does not notice the end, the bot goes on itself.
        put("SCHEDULER_HOURS", wakeTimes.searchHours(wanted).toString())
        put("STEAM_CLAIM_DLC", wanted.steamDlcs.toString())
        put("STEAM_SEARCH", wanted.steamSearch.toString())
        put("MS_CLAIM_DLC", wanted.microsoftDlcs.toString())
        put("VNC_LOGIN_TIMEOUT", Duration.ofMinutes(wanted.loginMinutes.toLong()).toSeconds().toString())
        // LootPanel tells the owner itself, wherever they want, and updates the image.
        listOf("LOGIN_REQUEST", "ERRORS", "UPDATES", "SUMMARY").forEach { put("NOTIFY_$it", "false") }
    }

    override fun needsContainer(instance: Instance) =
        instance.loginStore != null || browserStores[instance].isNotEmpty()

    /** Instead of the bot, only its browser with the login page of a store. The bot finds the login there later. */
    override fun command(instance: Instance): List<String> {
        val store = instance.loginStore ?: return emptyList()
        val profile = "$dataPath/browser/${store.browserProfile}"
        return listOf("sh", "-c", OPEN_BROWSER, "browser", "$profile/Default/Cookies") +
            BROWSER_OPTIONS + "--user-data-dir=$profile" + store.loginUrl
    }

    private companion object {
        /**
         * Chrome writes new cookies only every 30 seconds and loses the rest when it is stopped, and with them the
         * login. So it does not get the signal itself (setsid) but ends once the file has changed or the time is over.
         */
        val OPEN_BROWSER = """
            cookies=${'$'}1; shift
            setsid "${'$'}(command -v google-chrome-stable || command -v chromium)" "${'$'}@" &
            end() {
                touch /tmp/closing
                for _ in ${'$'}(seq 32); do
                    [ "${'$'}cookies" -nt /tmp/closing ] && break
                    sleep 1
                done
                kill ${'$'}!
            }
            trap end TERM
            wait
            wait
        """.trimIndent()

        /** Those of the bot. With another password store it could not read the cookies. */
        val BROWSER_OPTIONS = listOf(
            "--no-sandbox",
            "--no-first-run",
            "--password-store=basic",
            "--use-mock-keychain",
            "--restore-last-session",
            "--hide-crash-restore-bubble",
            "--disable-dev-shm-usage",
            "--window-size=1280,720",
            "--lang=en-US",
            // Without a graphics card there is no WebGL otherwise, and stores may refuse even correct captchas then.
            "--ignore-gpu-blocklist",
        )
    }
}
