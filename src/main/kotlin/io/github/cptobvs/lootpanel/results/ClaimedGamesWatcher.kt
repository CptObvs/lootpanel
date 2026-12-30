package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.notification.GamesClaimed
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.store.BrowserStores
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration

/** Reports newly claimed games. */
@Component
class ClaimedGamesWatcher(
    private val reader: GamesReader,
    private val claimedGames: ClaimedGameRepository,
    private val browserStores: BrowserStores,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : InstanceWatcher {
    override val types = setOf(BotType.GAMES)

    override fun check(instance: Instance) {
        val oldest = clock.instant() - NEWS_AGE
        val news = reader.read(instance.id).games
            .filter { it.state == GameState.CLAIMED && it.time?.isAfter(oldest) == true }
            .filter { claimedGames.add(instance.id, it.store, it.title) }
        if (news.isNotEmpty()) {
            val visited = browserStores[instance]
            val withCode = news.filter { it.code != null && REDEEMED_BY_BOT[it.redeemOn] !in visited }
            val claimed = GamesClaimed(news.map(FreeGame::title), withCode.map(FreeGame::title))
            events.publishEvent(UserNotification(instance.userId, claimed, instance.id))
        }
    }

    private companion object {
        /** Keeps the first check from reporting the games of the last years. */
        val NEWS_AGE: Duration = Duration.ofDays(1)

        /** The bot does it later in the same run if it visits the store. If that fails, [CodeReminder] helps. */
        val REDEEMED_BY_BOT = mapOf(
            "gog" to GameStore.GOG,
            "steam" to GameStore.STEAM,
            "microsoft store" to GameStore.MICROSOFT,
            "xbox" to GameStore.MICROSOFT,
        )
    }
}
