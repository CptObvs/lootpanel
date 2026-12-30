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
    val botId: String,
    val store: GameStore,
    val accountId: String,
    val displayName: String,
    val country: String,
    val session: String?,
    val renewAt: Instant,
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

/** The accounts of the bots at the stores where LootPanel claims itself, and what it has claimed there. */
@Repository
class StoreRepository(private val jdbc: JdbcClient) {
    fun findAll(botId: String): List<StoreAccount> =
        jdbc.sql("SELECT * FROM bot_accounts WHERE instance_id = ? ORDER BY store").param(botId)
            .query { row, _ -> account(row) }.list()

    fun find(botId: String, store: GameStore): StoreAccount? = findAll(botId).find { it.store == store }

    /** Whether another bot claims for the same account. */
    fun isTaken(store: GameStore, accountId: String, botId: String): Boolean =
        jdbc.sql("SELECT count(*) FROM bot_accounts WHERE store = ? AND account_id = ? AND instance_id <> ?")
            .params(store.name, accountId, botId).query(Int::class.java).single() > 0

    /** What was claimed for another account does not count for this one. */
    fun save(account: StoreAccount) {
        if (find(account.botId, account.store)?.accountId != account.accountId) {
            jdbc.sql("DELETE FROM bot_claims WHERE instance_id = ? AND store = ?")
                .params(account.botId, account.store.name).update()
            jdbc.sql("DELETE FROM told_offers WHERE instance_id = ? AND store = ?")
                .params(account.botId, account.store.name).update()
        }
        delete(account.botId, account.store)
        jdbc.sql(
            """
            INSERT INTO bot_accounts (instance_id, store, account_id, display_name, country, session, renew_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
        ).params(
            listOf(
                account.botId,
                account.store.name,
                account.accountId,
                account.displayName,
                account.country,
                account.session,
                account.renewAt.atOffset(ZoneOffset.UTC),
            ),
        ).update()
    }

    fun delete(botId: String, store: GameStore) {
        jdbc.sql("DELETE FROM bot_accounts WHERE instance_id = ? AND store = ?").params(botId, store.name).update()
    }

    /** Only if nobody has logged in again meanwhile. Returns false otherwise. */
    fun replaceSession(account: StoreAccount, session: String?, renewAt: Instant): Boolean = jdbc.sql(
        "UPDATE bot_accounts SET session = ?, renew_at = ? WHERE instance_id = ? AND store = ? AND session = ?",
    ).params(
        listOf(session, renewAt.atOffset(ZoneOffset.UTC), account.botId, account.store.name, account.session),
    ).update() > 0

    /** The next check gets new tokens. */
    fun expireTokens(account: StoreAccount, now: Instant) {
        val _ = replaceSession(account, account.session, now)
    }

    /** The newest first. */
    fun findClaims(botId: String, store: GameStore): List<StoreClaim> =
        jdbc.sql("SELECT * FROM bot_claims WHERE instance_id = ? AND store = ? ORDER BY tried_at DESC, title")
            .params(botId, store.name)
            .query { row, _ ->
                StoreClaim(
                    offerId = row.getString("offer_id"),
                    title = row.getString("title"),
                    state = GameState.valueOf(row.getString("state")),
                    detail = row.getString("detail"),
                    onlyLook = row.getBoolean("only_look"),
                    triedAt = row.instant("tried_at"),
                    nextTryAt = row.instant("next_try_at"),
                )
            }
            .list()

    /** The claims at all stores in the same form as the games that the bot finds in its browser. */
    fun findGames(botId: String): List<FreeGame> =
        jdbc.sql("SELECT * FROM bot_claims WHERE instance_id = ? ORDER BY tried_at DESC, title").param(botId)
            .query { row, _ ->
                FreeGame(
                    title = row.getString("title"),
                    store = GameStore.valueOf(row.getString("store")),
                    state = GameState.valueOf(row.getString("state")),
                    detail = row.getString("detail"),
                    url = null,
                    time = row.instant("tried_at"),
                    code = null,
                    redeemOn = null,
                )
            }
            .list()

    /** Not if the user has connected another account meanwhile. */
    fun saveClaim(account: StoreAccount, claim: StoreClaim) {
        val (botId, store) = account
        if (find(botId, store)?.accountId != account.accountId) return
        jdbc.sql("DELETE FROM bot_claims WHERE instance_id = ? AND store = ? AND offer_id = ?")
            .params(botId, store.name, claim.offerId).update()
        jdbc.sql(
            """
            INSERT INTO bot_claims (instance_id, store, offer_id, title, state, detail, only_look, tried_at,
                next_try_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
        ).params(
            botId,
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

    /** Returns false if the user knows already, or has connected another account meanwhile. */
    fun addToldOffer(account: StoreAccount, offerId: String): Boolean = jdbc.sql(
        """
        INSERT INTO told_offers (instance_id, store, offer_id)
        SELECT instance_id, store, CAST(? AS varchar) FROM bot_accounts
        WHERE instance_id = ? AND store = ? AND account_id = ?
        ON CONFLICT DO NOTHING
        """,
    ).params(offerId, account.botId, account.store.name, account.accountId).update() > 0

    private fun account(row: ResultSet) = StoreAccount(
        botId = row.getString("instance_id"),
        store = GameStore.valueOf(row.getString("store")),
        accountId = row.getString("account_id"),
        displayName = row.getString("display_name"),
        country = row.getString("country"),
        session = row.getString("session"),
        renewAt = row.instant("renew_at"),
    )

    private fun ResultSet.instant(column: String) = getObject(column, OffsetDateTime::class.java).toInstant()
}
