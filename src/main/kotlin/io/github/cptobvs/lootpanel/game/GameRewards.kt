package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.leaderboard.GameRewardRepository
import io.github.cptobvs.lootpanel.leaderboard.LootChanged
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate

/** Experience and as many coins for playing. Each source counts once a day. */
@Component
class GameRewards(
    private val rewards: GameRewardRepository,
    private val coins: Coins,
    private val events: ApplicationEventPublisher,
    private val properties: AppProperties,
    private val clock: Clock,
) {
    fun today(): LocalDate = LocalDate.ofInstant(clock.instant(), properties.bots.timezone)

    fun add(userId: String, source: String, xp: Int) {
        if (!rewards.add(userId, today(), source, xp)) return
        coins.add(userId, CoinSource.PLAYING, xp.toLong())
        events.publishEvent(LootChanged)
    }
}
