package io.github.cptobvs.lootpanel.leaderboard

import io.github.cptobvs.lootpanel.bot.BotType
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.results.FreeGame
import io.github.cptobvs.lootpanel.results.GamesReader
import io.github.cptobvs.lootpanel.steam.SteamClaimRepository
import io.github.cptobvs.lootpanel.store.StoreRepository
import org.springframework.stereotype.Component

/** What the bots of a user have found, whether they got it or not. */
@Component
class BotGames(
    private val gamesReader: GamesReader,
    private val storeAccounts: StoreRepository,
    private val steamClaims: SteamClaimRepository,
) {
    fun of(bots: List<Instance>): List<FreeGame> = bots.filter { it.type == BotType.GAMES }
        .flatMap { gamesReader.read(it.id).games + storeAccounts.findGames(it.id) }
        .plus(bots.filter { it.type == BotType.STEAM }.flatMap { steamClaims.findAll(it.id) })
}
