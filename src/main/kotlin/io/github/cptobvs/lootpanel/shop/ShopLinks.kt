package io.github.cptobvs.lootpanel.shop

import io.github.cptobvs.lootpanel.cover.GameSearch
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Links rewards to their game if nobody has chosen it, for example codes from a bot. */
@Component
class ShopLinks(private val shop: ShopRepository, private val games: GameSearch, private val clock: Clock) {
    private val triedAt = mutableMapOf<String, Instant>()

    @Scheduled(initialDelayString = INTERVAL, fixedDelayString = INTERVAL)
    fun check() {
        val now = clock.instant()
        val open = shop.findRewards().filter { it.url == null }
        triedAt.keys.retainAll(open.map(Reward::id).toSet())
        open.filter { reward -> triedAt[reward.id]?.let { it < now - RETRY } != false }.take(MAX_AT_ONCE).forEach {
            triedAt[it.id] = now
            games.find(it.title, hint = it.note)?.let { game -> shop.link(it.id, game.url) }
        }
    }

    private companion object {
        const val INTERVAL = "\${app.shop-link-interval}"

        /** The stores only allow some searches per minute. */
        const val MAX_AT_ONCE = 5

        /** A store may not have answered, or may get the game later. */
        val RETRY: Duration = Duration.ofDays(1)
    }
}
