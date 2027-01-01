package io.github.cptobvs.lootpanel.instance

import com.fasterxml.jackson.annotation.JsonValue
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.NamedValue
import io.github.cptobvs.lootpanel.store.StoreAccount
import io.github.cptobvs.lootpanel.store.StoreRepository
import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap

enum class LoginState(
    @get:JsonValue override val value: String,
) : NamedValue {
    /** The browser shows the store, and the bot waits for the user. */
    WAITING("waiting"),

    /** The browser shows a captcha, and the bot waits for the user to solve it. */
    CAPTCHA("captcha"),
    SIGNED_IN("signed_in"),

    /** The login failed or took too long. The bot asks again once the user starts it. */
    MISSED("missed"),

    /** The store has nothing for free, and the bot only asks for a login when it has. */
    NOT_NEEDED("not_needed"),
}

/** @property connected LootPanel itself is logged in there, so the bot does not need its browser */
data class StoreLogin(val store: GameStore, val state: LoginState, val connected: Boolean = false)

/** Logins of the games bots. What the running ones tell about them is kept here, by instance. */
@Component
class StoreLogins(private val accounts: StoreRepository) {
    private val told = PerRun<List<StoreLogin>>()

    /**
     * Where nobody has logged in when the bot asked, by instance. It does not open these login pages again by itself:
     * trying every day without success is what makes stores suspicious.
     */
    private val missed = ConcurrentHashMap<String, Set<GameStore>>()

    /** The stores that wait for the user. Whoever has logged in meanwhile has told LootPanel so. */
    fun missedStores(instance: Instance): Set<GameStore> =
        missed[instance.id].orEmpty() - instance.signedInStores.toSet()

    /** The user is there, so the bot may ask for the logins once more. */
    fun askAgain(instanceId: String) {
        missed -= instanceId
    }

    /** What the bot tells, and otherwise what is known from before. */
    operator fun get(instance: Instance): List<StoreLogin> {
        if (instance.stores.isEmpty()) return emptyList()
        val waiting = missedStores(instance)
        val connected = accounts.findAll(instance.id).associateBy(StoreAccount::store)
        val fromOutput = told[instance].orEmpty().associateBy(StoreLogin::store)
        return instance.stores.mapNotNull { store ->
            connected[store]?.let {
                val state = if (it.session == null) LoginState.MISSED else LoginState.SIGNED_IN
                return@mapNotNull StoreLogin(store, state, connected = true)
            }
            val known = when (store) {
                in instance.signedInStores -> StoreLogin(store, LoginState.SIGNED_IN)
                in waiting -> StoreLogin(store, LoginState.MISSED)
                else -> null
            }
            fromOutput[store]?.takeIf { it.state != LoginState.NOT_NEEDED } ?: known ?: fromOutput[store]
        }
    }

    /** Returns whether something changed. */
    fun update(instance: Instance, logins: List<StoreLogin>): Boolean {
        val (failed, others) = logins.partition { it.state == LoginState.MISSED }
        missed.merge(instance.id, failed.map(StoreLogin::store).toSet()) { before, now ->
            before - others.map(StoreLogin::store).toSet() + now
        }
        return told.update(instance, logins.ifEmpty { null })
    }

    companion object {
        /** What Free-Games-Claimer-Remaster tells in its output, which has one store after the other. */
        fun find(lines: List<String>, stores: List<GameStore>): List<StoreLogin> =
            StoreLoginParser().apply { lines.forEach(::read) }.logins(stores)

        /** Whether the bot has nothing more to do until its next run. It also waits for the user before that. */
        fun isFinished(lines: List<String>) =
            lines.lastOrNull { RUN_STARTS in it || RUN_ENDS in it }?.contains(RUN_ENDS) == true
    }
}

private const val RUN_STARTS = "Starting claiming run"
private const val RUN_ENDS = "Claiming run complete"

private class StoreLoginParser {
    private class Progress {
        var signedIn = false
        var asked = false
        var waiting = false
        var sawCaptcha = false
        var waitsForCaptcha = false
        var nothingFree = false

        /** Games whose captcha nobody solved. The bot shows a new one as soon as the user opens its browser. */
        val kept = mutableSetOf<String>()
    }

    private val stores = mutableMapOf<GameStore, Progress>()
    private var current: GameStore? = null
    private var finished = false
    private var userCame = false

    fun read(line: String) {
        // The bot reports each look at the page while it waits.
        if (DEBUG in line) return
        if (RUN_STARTS in line) return startRun()
        if (RUN_ENDS in line) return endRun()
        // The run only ends once this wait is over, but all stores had their turn.
        if (ONLY_KEPT_LEFT in line) return endStores()
        if (USER_CAME in line) userCame = true
        if (KEPT_ENDS.any { it in line }) stores.values.forEach { store -> store.kept.removeIf { "'$it'" in line } }
        val named = GameStore.entries.firstOrNull {
            "[${it.logName}]" in line || "(${it.logName})" in line || "${it.logName} is behind a" in line
        }
        named?.let(::switchTo)
        val store = stores.getOrPut(current ?: return, ::Progress)
        when {
            SIGNED_IN in line -> {
                store.signedIn = true
                store.waiting = false
            }

            SIGNED_OUT in line -> {
                store.signedIn = false
            }

            KEEPS in line -> {
                store.kept += line.substringAfter("'").substringBeforeLast("' $KEEPS")
            }

            userCame && STORE_ENDS in line -> {
                store.kept.clear()
                store.waiting = false
                userCame = false
            }

            CAPTCHA in line -> {
                store.sawCaptcha = true
            }

            ASKS in line -> {
                store.asked = true
                store.waiting = true
                store.waitsForCaptcha = store.sawCaptcha
                store.sawCaptcha = false
            }

            STILL_WAITS in line -> {
                store.waiting = true
            }

            FAILED.any { it in line } -> {
                store.asked = true
                store.waiting = false
                // Without an answer to the captcha, the bot could not even look whether it is logged in.
                if (!store.waitsForCaptcha) store.signedIn = false
            }

            NOTHING_FREE.any { it in line } -> {
                store.nothingFree = true
            }

            // Nothing tells that a captcha was solved, but the store goes on.
            store.waitsForCaptcha && named != null -> {
                store.waiting = false
            }
        }
    }

    /** Logins outlast a run, everything else starts again. */
    private fun startRun() {
        switchTo(null)
        finished = false
        stores.values.removeIf { !it.signedIn }
        stores.values.forEach { it.kept.clear() }
        userCame = false
    }

    private fun endRun() {
        endStores()
        stores.values.forEach { it.kept.clear() }
    }

    private fun endStores() {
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
            progress.waiting -> if (progress.waitsForCaptcha) LoginState.CAPTCHA else LoginState.WAITING

            progress.kept.isNotEmpty() -> LoginState.CAPTCHA

            progress.signedIn -> LoginState.SIGNED_IN

            progress.nothingFree && !progress.asked -> LoginState.NOT_NEEDED

            progress.waitsForCaptcha -> null

            // Steam does not mention a login that still works.
            progress.asked -> LoginState.MISSED

            else -> null
        }
    }

    private companion object {
        const val DEBUG = " DEBUG "
        const val SIGNED_IN = "Signed in as:"
        const val SIGNED_OUT = "Not signed in"
        const val CAPTCHA = "captcha human-check"
        const val ASKS = "to finish manually (waiting"
        const val STILL_WAITS = "Still waiting for you"

        /** The second one: Steam gives up after seconds, because it takes its login page for a login. */
        val FAILED = listOf("due to login failure", "Could not verify login, continuing as")

        /** Since version 1.20. */
        const val KEEPS = "waits for you in noVNC until"
        const val ONLY_KEPT_LEFT = "Waiting for you in noVNC until"
        const val USER_CAME = "You opened noVNC, so"
        const val STORE_ENDS = "claimer finished"
        val KEPT_ENDS = listOf("Claimed '", "Nobody came for '", "Trying once more by itself")
        val NOTHING_FREE = listOf("No free games found", "No free giveaway")
    }
}
