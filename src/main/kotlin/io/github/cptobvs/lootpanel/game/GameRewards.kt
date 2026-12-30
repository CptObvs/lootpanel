package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.leaderboard.GameRewardRepository
import io.github.cptobvs.lootpanel.leaderboard.LootChanged
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate

/** Experience for playing. Each source counts once a day, so nobody gains by letting a friend win again and again. */
@Component
class GameRewards(
    private val rewards: GameRewardRepository,
    private val events: ApplicationEventPublisher,
    private val properties: AppProperties,
    private val clock: Clock,
) {
    fun today(): LocalDate = LocalDate.ofInstant(clock.instant(), properties.bots.timezone)

    fun add(userId: String, source: String, xp: Int) {
        if (rewards.add(userId, today(), source, xp)) events.publishEvent(LootChanged)
    }
}
