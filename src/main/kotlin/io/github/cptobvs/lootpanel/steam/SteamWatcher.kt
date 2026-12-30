package io.github.cptobvs.lootpanel.steam

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.Bots
import io.github.cptobvs.lootpanel.console.ConsoleService
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceUpdates
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.instance.PerRun
import io.github.cptobvs.lootpanel.instance.SteamStates
import io.github.cptobvs.lootpanel.notification.SteamLoginNeeded
import io.github.cptobvs.lootpanel.notification.UserNotification
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/** Follows what a Steam bot does, remembers its games and tells it which ones to skip. */
@Component
class SteamWatcher(
    private val client: SteamClient,
    private val states: SteamStates,
    private val games: SteamGameRepository,
    private val console: ConsoleService,
    private val bots: Bots,
    private val events: ApplicationEventPublisher,
    private val updates: InstanceUpdates,
    private val claimer: SteamClaimer,
) : InstanceWatcher {
    /** The bots that have to search again. */
    private val outdated = PerRun<Boolean>()

    override val types = setOf(BotType.STEAM)

    override fun check(instance: Instance) {
        val report = client.read(instance)
        val state = report.state ?: return
        val previous = states[instance]
        if (states.update(instance, state)) {
            if (!updates.publish(instance)) return
            val isNews = previous == null || previous.signedIn
            if (isNews && !state.signedIn) {
                val notification = SteamLoginNeeded(bots.nameOf(instance))
                events.publishEvent(UserNotification(instance.userId, notification, instance.id))
            }
        }
        if (state.signedIn) {
            remember(instance, report.games)
            applyChoice(instance, isCollecting = state.farming.isNotEmpty())
            claimer.claimNext(instance)
        }
    }

    /**
     * The bot searches for games once and then works through its list for days. It does not add games that are wanted
     * again, and keeps those that it learned to skip while it was searching. So it must search again afterwards.
     */
    private fun applyChoice(instance: Instance, isCollecting: Boolean) {
        val unwanted = games.findAll(instance.id).filterNot { instance.wantsGame(it.appId.toString()) }
            .mapTo(mutableSetOf(), KnownGame::appId)
        if (client.skipOnly(instance, unwanted)) {
            outdated.update(instance, true)
        } else if (isCollecting && outdated[instance] == true) {
            client.searchAgain(instance)
            outdated.update(instance, null)
        }
    }

    /** There is no counter for collected cards, so each game must have fewer left than before. */
    private fun remember(instance: Instance, current: List<GameToFarm>) {
        val known = games.findAll(instance.id).associateBy(KnownGame::appId)
        val listed = current.associateBy(GameToFarm::appId)
        val finished = (finishedGames(instance) - listed.keys).mapNotNull(known::get)
            .map { GameToFarm(it.appId, it.name, cardsLeft = 0) }
        (listed.values + finished).forEach { game ->
            val before = known[game.appId]
            val collected = before?.let { (it.cardsLeft - game.cardsLeft).coerceAtLeast(0) } ?: 0
            val now = KnownGame(game.appId, game.name, game.cardsLeft, (before?.cardsCollected ?: 0) + collected)
            if (now != before) games.save(instance.id, now)
        }
    }

    /** Games also leave the bot's list for other reasons, so only its output tells that one is done. */
    private fun finishedGames(instance: Instance): Set<Long> =
        console.recentLines(instance, RECENT_LINES).mapNotNull { FINISHED.find(it) }
            .mapNotNullTo(mutableSetOf()) { it.groupValues[1].toLongOrNull() }

    private companion object {
        const val RECENT_LINES = 200
        val FINISHED = Regex("""Farming status for (\d+) \(.*\): 0 cards remaining$""")
    }
}
