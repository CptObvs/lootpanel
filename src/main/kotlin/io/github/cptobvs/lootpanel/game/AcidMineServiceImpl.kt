package io.github.cptobvs.lootpanel.game

import io.github.cptobvs.lootpanel.coin.CoinSource
import io.github.cptobvs.lootpanel.coin.Coins
import io.github.cptobvs.lootpanel.common.ConflictException
import io.github.cptobvs.lootpanel.common.NotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.time.Clock

@Service
class AcidMineServiceImpl(
    private val visits: AcidMineRepository,
    private val coins: Coins,
    private val json: JsonMapper,
    private val clock: Clock,
) : AcidMineService {
    override fun find(userId: String) = response(visits.find(userId)?.let { json.readValue<AcidVisit>(it) })

    @Transactional
    override fun enter(userId: String): AcidMineResponse {
        val last = visits.findLocked(userId)?.let { json.readValue<AcidVisit>(it) }
        // Another tab may have been first.
        if (last != null && !AcidMine.isOver(last)) return response(last)
        val now = clock.instant()
        if (last != null && now < last.enteredAt + AcidMine.PAUSE) {
            throw ConflictException("The acid mine is still closed")
        }
        if (coins.balance(userId) >= AcidMine.LIMIT) throw ConflictException("You still have enough coins")
        val visit = AcidMine.enter(now)
        val state = json.writeValueAsString(visit)
        if (last != null) {
            visits.save(userId, state)
        } else if (!visits.add(userId, state)) {
            return find(userId)
        }
        return response(visit)
    }

    @Transactional
    override fun turn(userId: String, stone: Int) = change(userId) { AcidMine.turn(it, stone) }

    @Transactional
    override fun leave(userId: String) = change(userId) { it.copy(left = true) }

    private fun change(userId: String, change: (AcidVisit) -> AcidVisit): AcidMineResponse {
        val state = visits.findLocked(userId) ?: throw NotFoundException("Game not found")
        val before = json.readValue<AcidVisit>(state)
        if (AcidMine.isOver(before)) throw ConflictException("This game is over")
        val after = change(before)
        visits.save(userId, json.writeValueAsString(after))
        if (AcidMine.isOver(after)) coins.add(userId, CoinSource.ACID_MINE, AcidMine.loot(after))
        return response(after)
    }

    private fun response(visit: AcidVisit?): AcidMineResponse {
        val over = visit == null || AcidMine.isOver(visit)
        return AcidMineResponse(
            stones = visit?.stones.orEmpty().mapIndexed { stone, coins ->
                coins.takeIf { over || stone in visit.opened }
            },
            loot = visit?.let(AcidMine::loot) ?: 0,
            over = over,
            burned = visit != null && AcidMine.isBurned(visit),
            limit = AcidMine.LIMIT,
            opensAt = visit?.let { it.enteredAt + AcidMine.PAUSE }?.takeIf { over && it > clock.instant() },
        )
    }
}
