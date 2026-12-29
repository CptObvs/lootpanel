package io.github.cptobvs.lootpanel.results

import io.github.cptobvs.lootpanel.bot.BotFiles
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.common.parseUtc
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.stereotype.Component
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.READ
import java.sql.ResultSet
import kotlin.io.path.deleteIfExists
import kotlin.io.path.writeBytes

/** Reads the SQLite database of Free-Games-Claimer-Remaster. */
@Component
class GamesReader(private val files: BotFiles) {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** All games, newest first, and the accounts that the bot was logged in with. */
    fun read(instanceId: String): FreeGamesResponse {
        val database = files.directory(instanceId).resolve(BotFiles.DATA_DIRECTORY).resolve("fgc.db")
        return try {
            readCopy(database)
        } catch (e: IOException) {
            unreadable(instanceId, e)
        } catch (e: DataAccessException) {
            unreadable(instanceId, e)
        }
    }

    /** A copy neither blocks the bot nor follows links that it may have created. */
    private fun readCopy(database: Path): FreeGamesResponse {
        if (!Files.isRegularFile(database, NOFOLLOW_LINKS)) return NOTHING
        val content = Files.newInputStream(database, READ, NOFOLLOW_LINKS).use { it.readNBytes(MAX_BYTES + 1) }
        if (content.size > MAX_BYTES) throw IOException("The file is too large")
        val copy = Files.createTempFile("games", ".db")
        try {
            copy.writeBytes(content)
            return query(JdbcClient.create(DriverManagerDataSource("jdbc:sqlite:$copy")))
        } finally {
            copy.deleteIfExists()
        }
    }

    private fun query(jdbc: JdbcClient): FreeGamesResponse {
        val rows = jdbc.sql(QUERY)
            .query { row, _ -> toGame(row)?.let { game -> StoreAccount(game.store, row.getString("user")) to game } }
            .list()
            .filterNotNull()
        val accounts = rows.map { (account, _) -> account }.distinct().filter { it.name != UNKNOWN_ACCOUNT }
        return FreeGamesResponse(accounts, rows.map { (_, game) -> game })
    }

    /** Null for stores that LootPanel does not offer. */
    private fun toGame(row: ResultSet): FreeGame? {
        val store = STORES[row.getString("store")] ?: return null
        val status = row.getString("status")
        val isRedeemed = REDEEMED in status
        return FreeGame(
            title = row.getString("title"),
            store = store,
            state = when {
                isRedeemed || status.startsWith("claimed") -> GameState.CLAIMED
                status == "existed" -> GameState.OWNED
                else -> GameState.OPEN
            },
            detail = status,
            url = row.getString("url")?.takeIf { it.startsWith("https://") },
            time = parseUtc(row.getString("updated_at")),
            // The bot redeems some codes itself.
            code = row.getString("code")?.takeIf { it.isNotEmpty() && !isRedeemed },
            redeemOn = row.getString("redeem_on"),
        )
    }

    /** Happens while the bot is just writing. The next attempt finds the games. */
    private fun unreadable(instanceId: String, cause: Exception): FreeGamesResponse {
        logger.debug("Could not read the games of {}: {}", instanceId, cause.message)
        return NOTHING
    }

    private companion object {
        const val MAX_BYTES = 5 * 1024 * 1024
        val NOTHING = FreeGamesResponse(emptyList(), emptyList())

        const val UNKNOWN_ACCOUNT = "unknown"

        /** Part of the states "claimed and redeemed", "already redeemed" and "redeemed". */
        const val REDEEMED = "redeemed"
        val STORES = GameStore.entries.associateBy(GameStore::value)

        /** Leaves out what is only listed there to skip it, and what is no game. */
        const val QUERY = """
            SELECT store, user, title, url, status, code, updated_at,
                CASE WHEN json_valid(extra) THEN json_extract(extra, '$.external_store') END AS redeem_on
            FROM claimed_games
            WHERE status NOT IN ('free_to_play', 'not_steam', 'failed:missing_base', 'skipped:paid', 'skipped:ended')
                AND title <> 'IndieGala wheel of fortune'
            ORDER BY updated_at DESC LIMIT 500"""
    }
}
