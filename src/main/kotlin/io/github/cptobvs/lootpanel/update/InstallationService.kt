package io.github.cptobvs.lootpanel.update

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.common.NamedValue

/** Installs new versions of LootPanel itself. */
interface InstallationService {
    fun status(): InstallationResponse

    /** Save the database and ask the server to install the newest version. */
    fun start()
}

enum class InstallationState(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** Only possible after install.sh has set it up. */
    UNAVAILABLE("unavailable"),
    READY("ready"),

    /** The server has not reacted yet. */
    REQUESTED("requested"),
    RUNNING("running"),
    SUCCEEDED("succeeded"),
    FAILED("failed"),
}

/** @property log the last lines of the output of the last or current installation */
data class InstallationResponse(val state: InstallationState, val log: List<String>)
