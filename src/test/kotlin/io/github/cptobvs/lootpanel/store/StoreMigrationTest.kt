package io.github.cptobvs.lootpanel.store

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.postgresql.PostgreSQLContainer
import javax.sql.DataSource
import kotlin.test.assertEquals

/** Accounts of users become accounts of bots. */
class StoreMigrationTest {
    private fun migrate(source: DataSource, target: String) {
        val _ = Flyway.configure().dataSource(source).target(target).load().migrate()
    }

    private fun check(source: DataSource) {
        migrate(source, "24")
        val jdbc = JdbcClient.create(source)
        val now = "CURRENT_TIMESTAMP"

        fun run(sql: String) {
            val _ = jdbc.sql(sql).update()
        }
        for (user in listOf("without", "with")) {
            run(
                "INSERT INTO users (id, username, password_hash, role, created_at) VALUES ('$user', '$user', 'x', 'USER', $now)",
            )
            for (store in listOf("EPIC", "GOG")) {
                run(
                    """INSERT INTO store_accounts (user_id, store, account_id, display_name, country, session, renew_at,
                    claims_mobile, claims_discounts) VALUES ('$user', '$store', '$user', 'Alice', 'DE', 'secret', $now,
                    false, ${store == "EPIC"})""",
                )
            }
            run(
                """INSERT INTO store_claims (user_id, store, offer_id, title, state, detail, only_look, tried_at,
                next_try_at) VALUES ('$user', 'EPIC', 'o1', 'Game', 'CLAIMED', '', false, $now, $now)""",
            )
        }
        for ((id, created) in listOf("old" to "2026-01-01", "new" to "2026-02-01")) {
            run(
                """INSERT INTO miner_instances (id, user_id, miner_type, status, streamers, stores, search_on_start,
                steam_dlcs, steam_search, epic_dlcs, epic_android, epic_ios, microsoft_dlcs, login_minutes, created_at,
                signed_in_stores)
                VALUES ('$id', 'with', 'GamesClaimer', 'STOPPED', CAST(ARRAY[] AS varchar ARRAY),
                CAST(ARRAY['EPIC', 'STEAM'] AS varchar ARRAY), false, false, true, true, true, true, false, 30,
                '$created 12:00:00+00',
                CAST(ARRAY['EPIC'${if (id == "old") ", 'STEAM'" else ""}] AS varchar ARRAY))""",
            )
        }
        migrate(source, "latest")

        fun list(sql: String) = jdbc.sql(sql).query(String::class.java).list()
        val accounts = "SELECT instance_id || ' ' || store FROM bot_accounts ORDER BY 1"
        assertEquals(listOf("old EPIC", "old GOG", "without EPIC", "without GOG"), list(accounts))
        assertEquals(listOf("old", "without"), list("SELECT instance_id FROM bot_claims ORDER BY 1"))
        val stores = "SELECT id || ' ' || array_to_string(stores, ',') FROM miner_instances ORDER BY 1"
        val expected = listOf("new EPIC,STEAM", "old EPIC,STEAM,GOG", "without EPIC,GOG")
        assertEquals(expected, list(stores))
        val signedIn = "SELECT id || ' ' || array_to_string(signed_in_stores, ',') FROM miner_instances ORDER BY 1"
        assertEquals(listOf("new ", "old STEAM", "without "), list(signedIn))
        val choices = "SELECT id FROM miner_instances WHERE epic_discounts AND NOT epic_android"
        assertEquals(listOf("without"), list(choices))
        assertEquals(listOf("new"), list("SELECT id FROM miner_instances WHERE NOT epic_discounts"))
        // The bot of those who had none starts by itself.
        assertEquals(listOf("without"), list("SELECT id FROM miner_instances WHERE retry_at IS NOT NULL"))
    }

    @Test
    fun `works with H2`() = check(
        DriverManagerDataSource(
            "jdbc:h2:mem:stores;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=DAY;" +
                "INIT=CREATE DOMAIN IF NOT EXISTS timestamptz AS timestamp with time zone",
        ),
    )

    @Test
    fun `works with Postgres`() = PostgreSQLContainer("postgres:18-alpine").use {
        it.start()
        check(DriverManagerDataSource(it.jdbcUrl, it.username, it.password))
    }
}
