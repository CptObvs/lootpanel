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
import java.net.URI
import java.net.URISyntaxException
import java.nio.file.Files
import java.sql.ResultSet
import java.time.Clock
import java.time.Duration
import kotlin.io.path.deleteIfExists
import kotlin.io.path.writeBytes

/** Reads the SQLite database of Free-Games-Claimer-Remaster. */
@Component
class GamesReader(private val files: BotFiles, private val clock: Clock) {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** All games, newest first, and the accounts that the bot was logged in with. */
    fun read(instanceId: String): FreeGamesResponse = try {
        files.read(instanceId, DATABASE)?.let(::queryCopy) ?: NOTHING
    } catch (e: IOException) {
        unreadable(instanceId, e)
    } catch (e: DataAccessException) {
        unreadable(instanceId, e)
    }

    /** Reading a copy does not block the bot. */
    private fun queryCopy(content: ByteArray): FreeGamesResponse {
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
        val over = clock.instant() - TRIES_SHOWN
        val games = rows.map { (_, game) -> game }.filterNot { isMissed(it) && it.time?.isBefore(over) == true }
        return FreeGamesResponse(accounts, games)
    }

    /** The bot tries again as long as a game is free, so an old failure is one that nobody can claim any more. */
    private fun isMissed(game: FreeGame) = game.state == GameState.OPEN && game.code == null

    /** Null for stores that LootPanel does not offer. */
    private fun toGame(row: ResultSet): FreeGame? {
        val store = STORES[row.getString("store")] ?: return null
        val status = row.getString("status")
        val isRedeemed = REDEEMED in status
        // The bot redeems some codes itself.
        val code = row.getString("code")?.takeIf { it.isNotEmpty() && !isRedeemed }
        val redeemOn = row.getString("redeem_on")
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
            code = code,
            redeemOn = redeemOn,
            redeemUrl = code?.let { redeemUrl(it, redeemOn, row.getString("redeem_url")) },
        )
    }

    private fun redeemUrl(code: String, redeemOn: String?, fromBot: String?): String? = when (redeemOn) {
        GameStore.GOG.value -> "https://www.gog.com/redeem/$code".takeIf { GOG_CODE.matches(code) }
        LEGACY_GAMES -> fromBot?.takeIf(::isLegacyGames)
        else -> null
    }

    /** Each of their games has its own page, and what the bot has written could lead anywhere. */
    private fun isLegacyGames(url: String): Boolean = try {
        val address = URI(url)
        address.scheme == "https" && ".${address.host}".endsWith(".legacygames.com")
    } catch (_: URISyntaxException) {
        false
    }

    /** Happens while the bot is just writing. The next attempt finds the games. */
    private fun unreadable(instanceId: String, cause: Exception): FreeGamesResponse {
        logger.debug("Could not read the games of {}: {}", instanceId, cause.message)
        return NOTHING
    }

    private companion object {
        const val DATABASE = "fgc.db"
        val NOTHING = FreeGamesResponse(emptyList(), emptyList())

        val TRIES_SHOWN: Duration = Duration.ofDays(14)

        const val UNKNOWN_ACCOUNT = "unknown"

        /** Part of the states "claimed and redeemed", "already redeemed" and "redeemed". */
        const val REDEEMED = "redeemed"
        val GOG_CODE = Regex("[A-Za-z0-9-]{4,40}")
        val STORES = GameStore.entries.associateBy(GameStore::value)

        /** Leaves out what is only listed there to skip it, and what is no game. */
        const val QUERY = """
            SELECT store, user, title, url, status, code, updated_at,
                CASE WHEN json_valid(extra) THEN json_extract(extra, '$.external_store') END AS redeem_on,
                CASE WHEN json_valid(extra) THEN json_extract(extra, '$.redeem_url') END AS redeem_url
            FROM claimed_games
            WHERE status NOT IN ('free_to_play', 'not_steam', 'failed:missing_base', 'skipped:paid', 'skipped:ended')
                AND title <> 'IndieGala wheel of fortune' AND NOT (title = 'Unknown' AND status LIKE 'failed%')
            ORDER BY updated_at DESC LIMIT 500"""
    }
}
