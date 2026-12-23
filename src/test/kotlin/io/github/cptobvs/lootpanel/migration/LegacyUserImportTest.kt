package io.github.cptobvs.lootpanel.migration

import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.docker.ContainerPhase
import io.github.cptobvs.lootpanel.docker.ContainerState
import io.github.cptobvs.lootpanel.user.UserRole
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.transaction.support.TransactionTemplate
import java.nio.file.Path
import java.sql.DriverManager
import java.time.Clock
import java.time.Instant
import kotlin.io.path.exists
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LegacyUserImportTest : IntegrationTest() {
    @Autowired private lateinit var transaction: TransactionTemplate

    @Autowired private lateinit var clock: Clock

    @TempDir lateinit var folder: Path

    private fun createDatabase(vararg statements: String) {
        val schema = checkNotNull(javaClass.getResource("/python-backend-schema.sql")).readText()
        DriverManager.getConnection("jdbc:sqlite:${folder.resolve("app.db")}").use { connection ->
            connection.createStatement().use { statement ->
                val structure = schema.split(";\n").filterNot { it.startsWith("BEGIN") || it.startsWith("COMMIT") }
                (structure + statements).filter(String::isNotBlank).forEach(statement::executeUpdate)
            }
        }
    }

    private fun import() = LegacyUserImport(jdbc, users, docker, transaction, clock, properties.copy(dataDir = folder))
        .run(DefaultApplicationArguments())

    @Test
    fun `takes over the users of the Python version and removes the old containers`() {
        createDatabase(
            """INSERT INTO users VALUES ('u1', 'alice', 'hash', 'admin', '2024-05-01 10:11:12.123456', 3)""",
            """INSERT INTO users VALUES ('u2', 'bob', 'hash', 'USER', '2024-06-01 10:11:12', 2)""",
            """INSERT INTO miner_instances VALUES ('i1', 'u1', 'RUNNING', 'abc', 5003, '2024-05-02 10:11:12.000001',
                '2024-05-03 00:00:00.000000', NULL, 'TwitchPointsMinerV2', 'alice_tv')""",
        )
        docker.states["miner-i1"] = ContainerState("miner-i1", ContainerPhase.RUNNING, 0, 0, "image")

        import()

        val alice = users.findByUsername("alice")!!
        assertEquals("u1", alice.id)
        assertEquals("hash", alice.passwordHash)
        assertEquals(UserRole.ADMIN, alice.role)
        assertEquals(3, alice.maxInviteCodes)
        assertEquals(Instant.parse("2024-05-01T10:11:12.123456Z"), alice.createdAt)
        assertEquals(2, users.count())
        assertEquals(0, instances.count())
        assertTrue(docker.states.isEmpty())
        assertFalse(folder.resolve("app.db").exists())
        assertTrue(folder.resolve("app.db.imported").exists())
        import() // A second start has nothing left to do.
    }

    @Test
    fun `takes over the users of the last SQLite version`() {
        createDatabase(
            "ALTER TABLE users ADD COLUMN token_version INTEGER DEFAULT 0 NOT NULL",
            "ALTER TABLE users ADD COLUMN discord_webhook VARCHAR",
            "INSERT INTO users VALUES ('u1', 'alice', 'hash', 'ADMIN', '2024-05-01 10:11:12', 3, 4, 'https://hook')",
        )
        import()
        val alice = users.findByUsername("alice")!!
        assertEquals(4, alice.tokenVersion)
        assertEquals("https://hook", alice.discordWebhook)
    }

    @Test
    fun `leaves existing users alone`() {
        createUser("boss", UserRole.ADMIN)
        createDatabase("INSERT INTO users VALUES ('u1', 'alice', 'hash', 'ADMIN', '2024-05-01 10:11:12', 3)")
        import()
        assertEquals(listOf("boss"), users.findAll().map { it.username })
        assertTrue(folder.resolve("app.db").exists())
    }
}
