package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import kotlin.random.Random

@Service
class ChestServiceImpl(
    private val chests: OpenedChestRepository,
    private val coins: Coins,
    private val events: ApplicationEventPublisher,
) : ChestService {
    override fun today(userId: String): ChestResponse {
        val opened = chests.findAll(userId)
        val today = coins.today()
        val xp = opened.find { it.day == today }?.xp
        // Only opening a chest saves the day, so afterwards there is nothing left to promise.
        val saved = if (xp == null) dayToSave(userId) else null
        return ChestResponse(xp, currentStreak(opened.map(OpenedChest::day).toSet() + setOfNotNull(saved), today))
    }

    @Transactional
    override fun open(userId: String): ChestResponse {
        val xp = if (Random.nextInt(JACKPOT_CHANCE) == 0) JACKPOT_XP else Random.nextInt(MIN_XP, MAX_XP + 1)
        if (chests.add(userId, OpenedChest(coins.today(), xp))) {
            dayToSave(userId)?.let {
                if (chests.add(userId, OpenedChest(it, 0))) chests.useShield(userId)
            }
            coins.add(userId, CoinSource.CHEST, xp.toLong())
            events.publishEvent(LootChanged)
        }
        return today(userId)
    }

    /** Yesterday, if only that is missing in a streak and the user has something against it. */
    private fun dayToSave(userId: String): LocalDate? {
        val yesterday = coins.today().minusDays(1)
        val days = chests.findAll(userId).map(OpenedChest::day)
        val isMissing = yesterday !in days && yesterday.minusDays(1) in days
        return yesterday.takeIf { isMissing && chests.hasShield(userId) }
    }

    private companion object {
        const val MIN_XP = 10
        const val MAX_XP = 50

        /** One in twenty chests is worth much more. */
        const val JACKPOT_CHANCE = 20
        const val JACKPOT_XP = 150
    }
}
