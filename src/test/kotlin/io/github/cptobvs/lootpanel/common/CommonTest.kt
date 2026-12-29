package io.github.cptobvs.lootpanel.common

import io.github.cptobvs.lootpanel.console.TerminalText
import io.github.cptobvs.lootpanel.instance.CrashDetector
import io.github.cptobvs.lootpanel.instance.CrashLevel
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CommonTest {
    @Test
    fun `reads timestamps of SQLite databases`() {
        assertEquals(Instant.parse("2024-05-01T10:11:12.120Z"), parseUtc("2024-05-01 10:11:12.120000"))
        assertEquals(Instant.parse("2024-05-01T10:11:12Z"), parseUtc("2024-05-01 10:11:12"))
        assertEquals(null, parseUtc("yesterday"))
    }

    @Test
    fun `does not count further than one above the limit`() {
        val window = SlidingWindow(Duration.ofDays(1), limit = 2, Clock.systemUTC())
        assertEquals(listOf(1, 2, 3, 3), List(4) { window.add("key") })
    }

    @Test
    fun `cleans terminal output`() {
        assertEquals(
            "\u001b[1;31mred\u001b[0m",
            TerminalText.clean("\u001b[2K\u001b[1;31mred\u001b[0m\r", keepColors = true),
        )
        assertEquals("title", TerminalText.clean("\u001b]0;window\u0007title", keepColors = false))
        assertNull(TerminalText.clean("\u001b[31m \u001b[0m", keepColors = true))
    }

    @Test
    fun `tells crash loops from single crashes`() {
        var now = Instant.EPOCH
        val clock = object : Clock() {
            override fun instant() = now

            override fun getZone() = ZoneOffset.UTC

            override fun withZone(zone: java.time.ZoneId?) = this
        }
        val detector = CrashDetector(clock)
        val start = clock.instant()
        (0..20).forEach { restarts ->
            assertEquals(CrashLevel.NONE, detector.judge("slow", restarts, start))
            now += CrashDetector.WINDOW.dividedBy(3)
        }
        assertEquals(CrashLevel.REPEATED, detector.judge("fast", CrashDetector.REPEATED_RESTARTS, now))
        assertEquals(CrashLevel.ENDLESS, detector.judge("fast", CrashDetector.MAX_RESTARTS, now))
        // Its crashes were spread over the time before the server was restarted.
        assertEquals(CrashLevel.NONE, detector.judge("old", CrashDetector.MAX_RESTARTS, start))

        val restart = now
        assertEquals(CrashLevel.REPEATED, detector.judge("recovers", CrashDetector.REPEATED_RESTARTS, restart))
        now += CrashDetector.RECOVERY
        assertEquals(CrashLevel.NONE, detector.judge("recovers", CrashDetector.REPEATED_RESTARTS, restart))
    }
}
