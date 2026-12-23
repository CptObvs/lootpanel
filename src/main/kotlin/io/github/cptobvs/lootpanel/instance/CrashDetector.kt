package io.github.cptobvs.lootpanel.instance

import java.time.Clock
import java.time.Duration
import java.time.Instant

enum class CrashLevel {
    /** A restart fixes single crashes. */
    NONE,

    /** Users should know, but the bot may still recover. */
    REPEATED,

    /** There is no point in starting it again. */
    ENDLESS,
}

/** Tells single crashes from bots that crash over and over. */
class CrashDetector(private val clock: Clock) {
    private val histories = HashMap<String, History>()

    /** Record Docker's restart counter and judge the crashes within the last [WINDOW]. */
    fun judge(key: String, restartCount: Int, startedAt: Instant?): CrashLevel {
        val now = clock.instant()
        val previous = histories[key]
        val history = previous?.takeIf { it.since > now - WINDOW && it.latestCount <= restartCount }
            ?: History(now, if (isNew(previous, startedAt, now)) 0 else restartCount)
        if (restartCount > history.latestCount) {
            history.latestCount = restartCount
            history.latestCrash = now
        }
        histories[key] = history

        val crashes = restartCount - history.firstCount
        return when {
            crashes >= MAX_RESTARTS -> CrashLevel.ENDLESS
            crashes >= REPEATED_RESTARTS && history.latestCrash > now - RECOVERY -> CrashLevel.REPEATED
            else -> CrashLevel.NONE
        }
    }

    /** A new container starts at zero. Its first crashes may have happened before the first look. */
    private fun isNew(previous: History?, startedAt: Instant?, now: Instant) =
        previous == null && startedAt != null && startedAt > now - WINDOW

    /** Forget all containers but these. */
    fun retain(keys: Set<String>) {
        histories.keys.retainAll(keys)
    }

    private class History(val since: Instant, val firstCount: Int) {
        var latestCount = firstCount
        var latestCrash: Instant = since
    }

    companion object {
        /**
         * Docker waits up to a minute between restarts, so this takes at least five minutes.
         * That lets bots survive a short loss of the internet connection.
         */
        const val MAX_RESTARTS = 15
        val WINDOW: Duration = Duration.ofMinutes(30)

        const val REPEATED_RESTARTS = 3

        /** Longer than Docker's longest wait. A bot without a crash for this long works again. */
        val RECOVERY: Duration = Duration.ofMinutes(2)
    }
}
