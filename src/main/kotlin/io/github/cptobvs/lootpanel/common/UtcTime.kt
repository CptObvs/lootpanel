package io.github.cptobvs.lootpanel.common

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Parse e.g. `2026-01-31 10:11:12.123456`, which is how SQLite databases often hold UTC. Null if it is something else. */
fun parseUtc(text: String?): Instant? = try {
    text?.let { LocalDateTime.parse(it.replace(' ', 'T')).toInstant(ZoneOffset.UTC) }
} catch (_: DateTimeException) {
    null
}

/** Parse e.g. `2026-01-31T10:11:12Z`. Null if it is something else. */
fun parseInstant(text: String?): Instant? = try {
    text?.let { Instant.parse(it) }
} catch (_: DateTimeException) {
    null
}
