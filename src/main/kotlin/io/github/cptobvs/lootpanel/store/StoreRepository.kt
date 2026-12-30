package io.github.cptobvs.lootpanel.store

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
data class StoreAccount(
    val userId: String,
    val store: GameStore,
    val accountId: String,
    val displayName: String,
    val country: String,
    val session: String?,
    val renewAt: Instant,
    val lastCheckedAt: Instant?,
    val options: StoreOptions,
)

/** @property onlyLook do not try to claim it again, only look whether the user has */
data class StoreClaim(
    val offerId: String,
    val title: String,
    val state: GameState,
    val detail: String,
    val onlyLook: Boolean,
    val triedAt: Instant,
    val nextTryAt: Instant,
)

/** The accounts of the users at the stores and what LootPanel has claimed for them. */
@Repository
class StoreRepository(private val jdbc: JdbcClient) {
    fun find(userId: String, store: GameStore): StoreAccount? =
        jdbc.sql("SELECT * FROM store_accounts WHERE user_id = ? AND store = ?").params(userId, store.name)
            .query { row, _ -> account(row) }.optional().orElse(null)

    /** Those that are logged in, without blocked users. */
    fun findActive(): List<StoreAccount> = jdbc.sql(
        """
        SELECT store_accounts.* FROM store_accounts JOIN users ON users.id = user_id
        WHERE session IS NOT NULL AND NOT blocked
        """,
    ).query { row, _ -> account(row) }.list()

    fun isTaken(store: GameStore, accountId: String, userId: String): Boolean =
        jdbc.sql("SELECT count(*) FROM store_accounts WHERE store = ? AND account_id = ? AND user_id <> ?")
            .params(store.name, accountId, userId).query(Int::class.java).single() > 0

    /** What was claimed for another account does not count for this one. */
    fun save(account: StoreAccount) {
        if (find(account.userId, account.store)?.accountId != account.accountId) {
            jdbc.sql("DELETE FROM store_claims WHERE user_id = ? AND store = ?")
                .params(account.userId, account.store.name).update()
        }
        delete(account.userId, account.store)
        jdbc.sql(
            """
            INSERT INTO store_accounts (user_id, store, account_id, display_name, country, session, renew_at,
                claims_mobile, claims_discounts)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
        ).params(
            listOf(
                account.userId,
                account.store.name,
                account.accountId,
                account.displayName,
                account.country,
                account.session,
                account.renewAt.atOffset(ZoneOffset.UTC),
                account.options.mobile,
                account.options.discounts,
            ),
        ).update()
    }

    fun delete(userId: String, store: GameStore) {
        jdbc.sql("DELETE FROM store_accounts WHERE user_id = ? AND store = ?").params(userId, store.name).update()
    }

    /** Returns false without an account. */
    fun setOptions(userId: String, store: GameStore, options: StoreOptions): Boolean = jdbc.sql(
        "UPDATE store_accounts SET claims_mobile = ?, claims_discounts = ? WHERE user_id = ? AND store = ?",
    ).params(options.mobile, options.discounts, userId, store.name).update() > 0

    /** Only if nobody has logged in again meanwhile. Returns false otherwise. */
    fun replaceSession(account: StoreAccount, session: String?, renewAt: Instant): Boolean = jdbc.sql(
        "UPDATE store_accounts SET session = ?, renew_at = ? WHERE user_id = ? AND store = ? AND session = ?",
    ).params(
        listOf(session, renewAt.atOffset(ZoneOffset.UTC), account.userId, account.store.name, account.session),
    ).update() > 0

    /** The next check gets new tokens. */
    fun expireTokens(account: StoreAccount, now: Instant) {
        val _ = replaceSession(account, account.session, now)
    }

    fun markAsChecked(account: StoreAccount, time: Instant) {
        jdbc.sql("UPDATE store_accounts SET last_checked_at = ? WHERE user_id = ? AND store = ?")
            .params(time.atOffset(ZoneOffset.UTC), account.userId, account.store.name).update()
    }

    /** The newest first. */
    fun findClaims(userId: String, store: GameStore): List<StoreClaim> =
        jdbc.sql("SELECT * FROM store_claims WHERE user_id = ? AND store = ? ORDER BY tried_at DESC, title")
            .params(userId, store.name)
            .query { row, _ ->
                StoreClaim(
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

    /** The claims at all stores in the same form as the games of the bots, the newest first. */
    fun findGames(userId: String): List<FreeGame> =
        jdbc.sql("SELECT * FROM store_claims WHERE user_id = ? ORDER BY tried_at DESC, title").param(userId)
            .query { row, _ ->
                FreeGame(
                    title = row.getString("title"),
                    store = GameStore.valueOf(row.getString("store")),
                    state = GameState.valueOf(row.getString("state")),
                    detail = row.getString("detail"),
                    url = null,
                    time = row.instant("tried_at")!!,
                    code = null,
                    redeemOn = null,
                )
            }
            .list()

    /** Not if the user has connected another account meanwhile. */
    fun saveClaim(account: StoreAccount, claim: StoreClaim) {
        val (userId, store) = account
        if (find(userId, store)?.accountId != account.accountId) return
        jdbc.sql("DELETE FROM store_claims WHERE user_id = ? AND store = ? AND offer_id = ?")
            .params(userId, store.name, claim.offerId).update()
        jdbc.sql(
            """
            INSERT INTO store_claims (user_id, store, offer_id, title, state, detail, only_look, tried_at, next_try_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
        ).params(
            userId,
            store.name,
            claim.offerId,
            claim.title,
            claim.state.name,
            claim.detail,
            claim.onlyLook,
            claim.triedAt.atOffset(ZoneOffset.UTC),
            claim.nextTryAt.atOffset(ZoneOffset.UTC),
        ).update()
    }

    private fun account(row: ResultSet) = StoreAccount(
        userId = row.getString("user_id"),
        store = GameStore.valueOf(row.getString("store")),
        accountId = row.getString("account_id"),
        displayName = row.getString("display_name"),
        country = row.getString("country"),
        session = row.getString("session"),
        renewAt = row.instant("renew_at")!!,
        lastCheckedAt = row.instant("last_checked_at"),
        options = StoreOptions(row.getBoolean("claims_mobile"), row.getBoolean("claims_discounts")),
    )

    private fun ResultSet.instant(column: String) = getObject(column, OffsetDateTime::class.java)?.toInstant()
}
