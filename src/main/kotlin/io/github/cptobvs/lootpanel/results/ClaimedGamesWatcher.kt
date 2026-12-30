package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceWatcher
import io.github.cptobvs.lootpanel.notification.GamesClaimed
import io.github.cptobvs.lootpanel.notification.UserNotification
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration

/** Reports newly claimed games. */
@Component
class ClaimedGamesWatcher(
    private val reader: GamesReader,
    private val claimedGames: ClaimedGameRepository,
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
            events.publishEvent(UserNotification(instance.userId, GamesClaimed(news.map { it.title }), instance.id))
        }
    }

    private companion object {
        /** Keeps the first check from reporting the games of the last years. */
        val NEWS_AGE: Duration = Duration.ofDays(1)
    }
}
