package io.github.cptobvs.lootpanel.check

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue

enum class CheckId(
    @get:JsonValue override val value: String,
) : NamedValue {
    DOCKER("docker"),
    DATABASE("database"),
    DISK("disk"),
    MEMORY("memory"),
    INTERNET("internet"),
    BACKUP("backup"),
    PASSWORD("password"),
    BOT_UI("bot_ui"),
    BOTS("bots"),
    UPDATES("updates"),
}

/** Sorted by urgency. */
enum class CheckLevel(
    @get:JsonValue override val value: String,
) : NamedValue {
    ERROR("error"),
    WARNING("warning"),

    /** The check itself did not work. */
    UNKNOWN("unknown"),
    OK("ok"),
}

/** One thing that can go wrong with the server. */
interface ServerCheck {
    val id: CheckId

    /** May block. Exceptions count as [CheckLevel.UNKNOWN]. */
    fun run(): CheckResult
}

data class CheckResult(
    val level: CheckLevel,
    /** What is affected, e.g. the names of bots. */
    val names: List<String> = emptyList(),
    /** What was measured, e.g. free bytes. */
    val value: Long? = null,
    val error: String? = null,
)
