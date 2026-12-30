package io.github.cptobvs.lootpanel.bot

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.instance.ClaimSettings
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.notification.NotificationKind
import io.github.cptobvs.lootpanel.settings.SettingsService
import io.github.cptobvs.lootpanel.user.UserRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.time.Duration

/** Claims paid games while they are free to keep, with Free-Games-Claimer-Remaster. */
@Component
class GamesBot(
    properties: AppProperties,
    private val users: UserRepository,
    private val panelSettings: SettingsService,
) : BrowserBot(properties.bots) {
    override val type = BotType.GAMES
    override val displayName = "Games Claimer"
    override val image = settings.images.games
    override val webUi = WebUi(containerPort = 7080, query = "?autoconnect=true&resize=scale")
    override val dataPath = "/fgc/data"

    override fun environment(instance: Instance) = buildMap {
        val wanted = instance.claimSettings ?: ClaimSettings()
        // The bot can wait long for a captcha of Epic, and the other stores would wait with it.
        put("STORES", instance.stores.sortedBy { it == GameStore.EPIC }.joinToString(",", transform = GameStore::value))
        putAll(schedule(wanted))
        // Each visit of a store can lead to a captcha.
        put("RUN_ON_STARTUP", (wanted.searchOnStart || instance.mustSearchOnStart).toString())
        put("STEAM_CLAIM_DLC", wanted.steamDlcs.toString())
        put("STEAM_SEARCH", wanted.steamSearch.toString())
        put("EG_CLAIM_DLC", wanted.epicDlcs.toString())
        put("MS_CLAIM_DLC", wanted.microsoftDlcs.toString())
        val platforms = listOfNotNull("android".takeIf { wanted.epicAndroid }, "ios".takeIf { wanted.epicIos })
        put("EG_MOBILE", platforms.isNotEmpty().toString())
        if (platforms.isNotEmpty()) put("EG_MOBILE_PLATFORMS", platforms.joinToString(","))
        put("VNC_LOGIN_TIMEOUT", Duration.ofMinutes(wanted.loginMinutes.toLong()).toSeconds().toString())
        val owner = users.findByIdOrNull(instance.userId)
        val wantsLogins = wanted.loginMessages && owner?.wants(NotificationKind.LOGINS) == true
        put("NOTIFY_LOGIN_REQUEST", wantsLogins.toString())
        put("NOTIFY_ERRORS", (owner?.wants(NotificationKind.BOTS) == true).toString())
        // LootPanel updates the image and reports claimed games itself.
        put("NOTIFY_UPDATES", "false")
        put("NOTIFY_SUMMARY", "false")
        owner?.discordWebhook?.let { put("DISCORD_WEBHOOK", it) }
    }

    /** Instead of the bot, only its browser with the login page of a store. The bot finds the login there later. */
    override fun command(instance: Instance): List<String> {
        val store = instance.loginStore ?: return emptyList()
        val profile = "$dataPath/browser/${store.browserProfile}"
        return listOf("sh", "-c", OPEN_BROWSER, "browser", "$profile/Default/Cookies") +
            BROWSER_OPTIONS + "--user-data-dir=$profile" + store.loginUrl
    }

    private fun schedule(wanted: ClaimSettings): Map<String, String> {
        val dailyAt = wanted.dailyAt
        if (dailyAt == null) {
            val hours = maxOf(panelSettings.get().gamesIntervalHours, wanted.intervalHours ?: 0)
            return mapOf("SCHEDULER_HOURS" to hours.toString())
        }
        return mapOf(
            "SCHEDULER_HOURS" to "0",
            "SCHEDULER_FIXED_TIMES" to dailyAt.toString(),
            "SCHEDULER_TIMEZONE" to settings.timezone.id,
        )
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
            // Without a graphics card there is no WebGL otherwise, and Epic refuses even correct captchas then.
            "--ignore-gpu-blocklist",
        )
    }
}
