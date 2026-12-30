package io.github.cptobvs.lootpanel.steam

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.results.FreeGame
import io.github.cptobvs.lootpanel.results.GameState
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

data class SteamTry(val state: GameState, val at: Instant)

/** @property triedAt when the bot has last asked for it */
data class SteamClaim(val offer: SteamOffer, val state: GameState, val detail: String, val triedAt: Instant)

/** What Steam bots have added to the libraries of their owners, or have tried to. */
@Repository
class SteamClaimRepository(private val jdbc: JdbcClient) {
    /** The newest first, in the same form as the games of the bot that claims them in all stores. */
    fun findAll(instanceId: String): List<FreeGame> = jdbc.sql(
        "SELECT * FROM steam_claims WHERE instance_id = ? ORDER BY tried_at DESC, title",
    ).param(instanceId).query { row, _ ->
        FreeGame(
            title = row.getString("title"),
            store = GameStore.STEAM,
            state = GameState.valueOf(row.getString("state")),
            detail = row.getString("detail"),
            url = "https://store.steampowered.com/app/${row.getLong("app_id")}",
            time = row.getObject("tried_at", OffsetDateTime::class.java).toInstant(),
            code = null,
            redeemOn = null,
        )
    }.list()

    /** The last answer for each package. */
    fun findTries(instanceId: String): Map<Long, SteamTry> = jdbc.sql(
        "SELECT package_id, state, tried_at FROM steam_claims WHERE instance_id = ?",
    ).param(instanceId).query { row, _ ->
        val triedAt = row.getObject("tried_at", OffsetDateTime::class.java).toInstant()
        row.getLong("package_id") to SteamTry(GameState.valueOf(row.getString("state")), triedAt)
    }.list().toMap()

    fun save(instanceId: String, claim: SteamClaim) {
        val triedAt = claim.triedAt.atOffset(ZoneOffset.UTC)
        val isKnown = jdbc.sql(
            "UPDATE steam_claims SET state = ?, detail = ?, tried_at = ? WHERE instance_id = ? AND package_id = ?",
        ).params(claim.state.name, claim.detail, triedAt, instanceId, claim.offer.packageId).update() > 0
        if (isKnown) return
        jdbc.sql(
            """INSERT INTO steam_claims (instance_id, package_id, app_id, title, state, detail, tried_at)
               VALUES (?, ?, ?, ?, ?, ?, ?)""",
        ).params(
            instanceId,
            claim.offer.packageId,
            claim.offer.appId,
            claim.offer.title,
            claim.state.name,
            claim.detail,
            triedAt,
        ).update()
    }
}
