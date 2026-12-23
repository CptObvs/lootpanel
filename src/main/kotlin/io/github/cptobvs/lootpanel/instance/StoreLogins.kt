package io.github.cptobvs.lootpanel.instance

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.NamedValue
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

enum class LoginState(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** The browser shows the store, and the bot waits for the user. */
    WAITING("waiting"),
    SIGNED_IN("signed_in"),

    /** The login failed or took too long. The bot asks again in its next run. */
    MISSED("missed"),

    /** The store has nothing for free, and the bot only asks for a login when it has. */
    NOT_NEEDED("not_needed"),
}

data class StoreLogin(val store: GameStore, val state: LoginState)

/** Logins of the games bots. What the running ones tell about them is kept here, by instance. */
@Component
class StoreLogins {
    private data class Known(val startedAt: Instant?, val logins: List<StoreLogin>)

    private val known = ConcurrentHashMap<String, Known>()

    /** What the bot tells, and otherwise what is known from before. */
    operator fun get(instance: Instance): List<StoreLogin> {
        val told = fromOutput(instance).associateBy(StoreLogin::store)
        return instance.stores.mapNotNull { store ->
            val known = StoreLogin(store, LoginState.SIGNED_IN).takeIf { store in instance.signedInStores }
            told[store]?.takeIf { it.state != LoginState.NOT_NEEDED } ?: known ?: told[store]
        }
    }

    private fun fromOutput(instance: Instance): List<StoreLogin> =
        known[instance.id]
            ?.takeIf { instance.status == InstanceStatus.RUNNING && it.startedAt == instance.lastStartedAt }
            ?.logins.orEmpty()

    /** Returns whether something changed. */
    fun update(instance: Instance, logins: List<StoreLogin>): Boolean {
        val previous = fromOutput(instance)
        known[instance.id] = Known(instance.lastStartedAt, logins)
        return previous != logins
    }

    companion object {
        /** What Free-Games-Claimer-Remaster tells in its output, which has one store after the other. */
        fun find(lines: List<String>, stores: List<GameStore>): List<StoreLogin> =
            StoreLoginParser().apply { lines.forEach(::read) }.logins(stores)
    }
}

private class StoreLoginParser {
    private class Progress {
        var signedIn = false
        var asked = false
        var waiting = false
        var nothingFree = false
    }

    private val stores = mutableMapOf<GameStore, Progress>()
    private var current: GameStore? = null
    private var finished = false

    fun read(line: String) {
        // The bot reports each look at the page while it waits.
        if (DEBUG in line) return
        if (RUN_STARTS in line) return startRun()
        if (RUN_ENDS in line) return endRun()
        GameStore.entries.firstOrNull { "[${it.logName}]" in line || "(${it.logName})" in line }?.let(::switchTo)
        val store = stores.getOrPut(current ?: return, ::Progress)
        when {
            SIGNED_IN.any { it in line } -> {
                store.signedIn = true
                store.waiting = false
            }

            SIGNED_OUT in line -> {
                store.signedIn = false
            }

            WAITS.any { it in line } -> {
                store.asked = true
                store.waiting = true
            }

            FAILED in line -> {
                store.asked = true
                store.waiting = false
                store.signedIn = false
            }

            NOTHING_FREE.any { it in line } -> {
                store.nothingFree = true
            }
        }
    }

    /** Logins outlast a run, everything else starts again. */
    private fun startRun() {
        switchTo(null)
        finished = false
        stores.values.removeIf { !it.signedIn }
    }

    private fun endRun() {
        switchTo(null)
        finished = true
    }

    private fun switchTo(store: GameStore?) {
        if (store == current) return
        stores[current]?.waiting = false
        current = store
    }

    fun logins(wanted: List<GameStore>) = wanted.mapNotNull { store ->
        stateOf(store)?.let { StoreLogin(store, it) }
    }

    private fun stateOf(store: GameStore): LoginState? {
        // Some stores are not even mentioned when they have nothing for free.
        val progress = stores[store] ?: return if (finished) LoginState.NOT_NEEDED else null
        return when {
            progress.waiting -> LoginState.WAITING
            progress.signedIn -> LoginState.SIGNED_IN
            progress.nothingFree && !progress.asked -> LoginState.NOT_NEEDED
            store != current -> LoginState.MISSED
            else -> null
        }
    }

    private companion object {
        const val DEBUG = " DEBUG "
        const val RUN_STARTS = "Starting claiming run"
        const val RUN_ENDS = "Claiming run complete"

        /** The second one: the user has logged in, but the bot could not read the name. */
        val SIGNED_IN = listOf("Signed in as:", "Could not verify login, continuing as")
        const val SIGNED_OUT = "Not signed in"
        val WAITS = listOf("to finish manually (waiting", "Still waiting for you")
        const val FAILED = "due to login failure"
        val NOTHING_FREE = listOf("No free games found", "No free giveaway")
    }
}
