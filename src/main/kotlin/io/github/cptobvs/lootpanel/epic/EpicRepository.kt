package io.github.cptobvs.lootpanel.epic

import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.results.FreeGame
import io.github.cptobvs.lootpanel.results.GameState
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** @property session encrypted, null once the user has to log in again */
data class EpicAccount(
    val userId: String,
    val epicId: String,
    val displayName: String,
    val country: String,
    val session: String?,
    val renewAt: Instant,
    val lastCheckedAt: Instant?,
)

/** @property onlyLook do not try to claim it again, only look whether the user has */
data class EpicClaim(
    val offerId: String,
    val title: String,
    val state: GameState,
    val detail: String,
    val onlyLook: Boolean,
    val triedAt: Instant,
    val nextTryAt: Instant,
)

/** The Epic accounts of the users and what LootPanel has claimed for them. */
@Repository
class EpicRepository(private val jdbc: JdbcClient) {
    fun find(userId: String): EpicAccount? =
        jdbc.sql("SELECT * FROM epic_accounts WHERE user_id = ?").param(userId)
            .query { row, _ -> account(row) }.optional().orElse(null)

    /** Those that are logged in, without blocked users. */
    fun findActive(): List<EpicAccount> = jdbc.sql(
        """
        SELECT epic_accounts.* FROM epic_accounts JOIN users ON users.id = user_id
        WHERE session IS NOT NULL AND NOT blocked
        """,
    ).query { row, _ -> account(row) }.list()

    fun isTaken(epicId: String, userId: String): Boolean =
        jdbc.sql("SELECT count(*) FROM epic_accounts WHERE epic_id = ? AND user_id <> ?").params(epicId, userId)
            .query(Int::class.java).single() > 0

    /** What was claimed for another account does not count for this one. */
    fun save(account: EpicAccount) {
        if (find(account.userId)?.epicId != account.epicId) {
            jdbc.sql("DELETE FROM epic_claims WHERE user_id = ?").param(account.userId).update()
        }
        delete(account.userId)
        jdbc.sql(
            """
            INSERT INTO epic_accounts (user_id, epic_id, display_name, country, session, renew_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """,
        ).params(
            listOf(
                account.userId,
                account.epicId,
                account.displayName,
                account.country,
                account.session,
                account.renewAt.atOffset(ZoneOffset.UTC),
            ),
        ).update()
    }

    fun delete(userId: String) {
        jdbc.sql("DELETE FROM epic_accounts WHERE user_id = ?").param(userId).update()
    }

    /** Only if nobody has logged in again meanwhile. Returns false otherwise. */
    fun replaceSession(account: EpicAccount, session: String?, renewAt: Instant): Boolean =
        jdbc.sql("UPDATE epic_accounts SET session = ?, renew_at = ? WHERE user_id = ? AND session = ?")
            .params(listOf(session, renewAt.atOffset(ZoneOffset.UTC), account.userId, account.session)).update() > 0

    /** The next check gets new tokens. */
    fun expireTokens(account: EpicAccount, now: Instant) {
        val _ = replaceSession(account, account.session, now)
    }

    fun markAsChecked(userId: String, time: Instant) {
        jdbc.sql("UPDATE epic_accounts SET last_checked_at = ? WHERE user_id = ?")
            .params(time.atOffset(ZoneOffset.UTC), userId).update()
    }

    /** The newest first. */
    fun findClaims(userId: String): List<EpicClaim> =
        jdbc.sql("SELECT * FROM epic_claims WHERE user_id = ? ORDER BY tried_at DESC, title").param(userId)
            .query { row, _ ->
                EpicClaim(
                    offerId = row.getString("offer_id"),
                    title = row.getString("title"),
                    state = GameState.valueOf(row.getString("state")),
                    detail = row.getString("detail"),
                    onlyLook = row.getBoolean("only_look"),
                    triedAt = row.instant("tried_at")!!,
                    nextTryAt = row.instant("next_try_at")!!,
                )
            }
            .list()

    /** In the same form as the games of the bots. */
    fun findGames(userId: String): List<FreeGame> = findClaims(userId).map {
        FreeGame(
            title = it.title,
            store = GameStore.EPIC,
            state = it.state,
            detail = it.detail,
            url = null,
            time = it.triedAt,
            code = null,
            redeemOn = null,
        )
    }

    /** Not if the user has connected another account meanwhile. */
    fun saveClaim(account: EpicAccount, claim: EpicClaim) {
        val userId = account.userId
        if (find(userId)?.epicId != account.epicId) return
        jdbc.sql("DELETE FROM epic_claims WHERE user_id = ? AND offer_id = ?").params(userId, claim.offerId).update()
        jdbc.sql(
            """
            INSERT INTO epic_claims (user_id, offer_id, title, state, detail, only_look, tried_at, next_try_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
        ).params(
            userId,
            claim.offerId,
            claim.title,
            claim.state.name,
            claim.detail,
            claim.onlyLook,
            claim.triedAt.atOffset(ZoneOffset.UTC),
            claim.nextTryAt.atOffset(ZoneOffset.UTC),
        ).update()
    }

    private fun account(row: ResultSet) = EpicAccount(
        userId = row.getString("user_id"),
        epicId = row.getString("epic_id"),
        displayName = row.getString("display_name"),
        country = row.getString("country"),
        session = row.getString("session"),
        renewAt = row.instant("renew_at")!!,
        lastCheckedAt = row.instant("last_checked_at"),
    )

    private fun ResultSet.instant(column: String) = getObject(column, OffsetDateTime::class.java)?.toInstant()
}
