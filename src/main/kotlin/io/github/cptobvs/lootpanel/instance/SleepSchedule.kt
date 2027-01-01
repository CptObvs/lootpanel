package io.github.cptobvs.lootpanel.instance

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.settings.SettingsService
import io.github.cptobvs.lootpanel.store.BrowserStores
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Games bots whose container has visited all stores. */
@Component
class FinishedRuns : PerRun<Boolean>()

/** When bots that sleep look again by themselves. */
@Component
class WakeTimes(
    private val browserStores: BrowserStores,
    private val settings: SettingsService,
    private val properties: AppProperties,
) {
    /** Null if something else wakes the bot, or nothing needs to. */
    operator fun get(bot: Instance): Instant? = when (bot.type) {
        BotType.GAMES -> bot.lastStartedAt?.takeIf { browserStores[bot].isNotEmpty() }?.let { nextSearch(bot, it) }
        BotType.TWITCH_DROPS -> bot.lastStoppedAt?.plus(DROPS_PAUSE)
        else -> null
    }

    private fun nextSearch(bot: Instance, last: Instant): Instant {
        val wanted = bot.claimSettings ?: ClaimSettings()
        val time = wanted.dailyAt ?: return last + Duration.ofHours(searchHours(wanted).toLong())
        val day = last.atZone(properties.bots.timezone)
        return day.with(time).let { if (it.isAfter(day)) it else it.plusDays(1) }.toInstant()
    }

    fun searchHours(wanted: ClaimSettings): Int =
        if (wanted.dailyAt !=
            null
        ) {
            HOURS_PER_DAY
        } else {
            maxOf(settings.get().gamesIntervalHours, wanted.intervalHours ?: 0)
        }

    private companion object {
        /** Twitch only tells the bot itself about new drops, and those last for many hours at least. */
        val DROPS_PAUSE: Duration = Duration.ofHours(2)
        const val HOURS_PER_DAY = 24
    }
}

/** Lets bots sleep that would only wait, so that they need no memory: after a search, and while there are no drops. */
@Component
class SleepSchedule(
    private val saver: PowerSaver,
    private val wakeTimes: WakeTimes,
    private val browserStores: BrowserStores,
    private val finished: FinishedRuns,
    private val outlooks: DropsOutlooks,
    private val clock: Clock,
) {
    @Scheduled(initialDelayString = INTERVAL, fixedDelayString = INTERVAL)
    fun check() {
        val now = clock.instant()
        val mustWake = { bot: Instance -> wakeTimes[bot]?.isAfter(now) == false }
        saver.apply(BotType.GAMES, canSleep = { finished[it] == true || browserStores[it].isEmpty() }, mustWake)
        saver.apply(BotType.TWITCH_DROPS, canSleep = { outlooks[it] != null }, mustWake)
    }

    private companion object {
        const val INTERVAL = "\${app.bots.sleep-interval}"
    }
}
