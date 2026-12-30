package io.github.cptobvs.lootpanel.coin

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.common.BadGatewayException
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.instance.KickLogins
import io.github.cptobvs.lootpanel.instance.TwitchActivations
import io.github.cptobvs.lootpanel.notification.DropsClaimed
import io.github.cptobvs.lootpanel.notification.GamesClaimed
import io.github.cptobvs.lootpanel.notification.UserNotification
import io.github.cptobvs.lootpanel.results.DropsReader
import io.github.cptobvs.lootpanel.store.StoreRepository
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.temporal.ChronoUnit

/** Pays for bots and what they find. A bot that waits for something worth it earns more than one that always runs. */
@Component
class CoinEarnings(
    private val instances: InstanceRepository,
    private val storeAccounts: StoreRepository,
    private val activations: TwitchActivations,
    private val kickLogins: KickLogins,
    private val drops: DropsReader,
    private val coins: Coins,
    private val clock: Clock,
) {
    @Scheduled(cron = "0 0 * * * *")
    fun payHour() {
        // Connected stores do the work of one bot without needing one.
        val active = instances.findActive()
        val bots = active.filterNot(::needsLogin).map { it.userId to it.savesPower } +
            storeAccounts.findActive().map { it.userId to true }.distinct()
        bots.groupBy({ it.first }, { it.second }).forEach { (userId, saving) ->
            // Whoever may have any number of bots shall not earn any number of coins.
            val paid = saving.sortedDescending().take(MAX_BOTS)
            coins.add(userId, CoinSource.BOTS, paid.size * PER_HOUR)
            coins.add(userId, CoinSource.SAVING, paid.count { it } * PER_HOUR)
        }
        // Nobody else watches what these bots claim.
        active.filter { it.type == BotType.TWITCH_DROPS }.forEach {
            coins.add(it.userId, CoinSource.LOOT, claimedLastHour(it) * DROP)
        }
    }

    private fun needsLogin(bot: Instance) = activations[bot] != null || kickLogins[bot]?.signedIn == false

    private fun claimedLastHour(bot: Instance): Int {
        val end = clock.instant().truncatedTo(ChronoUnit.HOURS)
        val hour = end - Duration.ofHours(1)..<end
        return try {
            drops.read(bot.id).count { it.claimedAt in hour }
        } catch (_: BadGatewayException) {
            0 // One bot must not hide the others.
        }
    }

    @EventListener
    fun onLoot(event: UserNotification) {
        val amount = when (val news = event.notification) {
            is GamesClaimed -> news.titles.size * GAME
            is DropsClaimed -> news.rewards.size * DROP
            else -> return
        }
        coins.add(event.userId, CoinSource.LOOT, amount)
    }

    private companion object {
        const val MAX_BOTS = 5
        const val PER_HOUR = 1L
        const val GAME = 50L
        const val DROP = 20L
    }
}
