package io.github.cptobvs.lootpanel.migration

import io.github.cptobvs.lootpanel.common.parseUtc
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.docker.DockerClient
import io.github.cptobvs.lootpanel.docker.DockerException
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.user.UserRepository
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import java.nio.file.Path
import java.sql.Timestamp
import java.time.Clock
import kotlin.io.path.exists
import kotlin.io.path.moveTo

/**
 * Takes the users over from the SQLite file of earlier versions, once. Everything else is set up anew,
 * so the containers of the old bots are removed. Their folders stay until an admin cleans up.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class LegacyUserImport(
    private val jdbc: JdbcClient,
    private val users: UserRepository,
    private val docker: DockerClient,
    private val transaction: TransactionTemplate,
    private val clock: Clock,
    properties: AppProperties,
) : ApplicationRunner {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val database = properties.dataDir.resolve("app.db")

    override fun run(args: ApplicationArguments) {
        if (!database.exists() || users.count() > 0) return
        val legacy = JdbcClient.create(DriverManagerDataSource("jdbc:sqlite:$database"))
        // Older versions lack some of the columns, so all are optional here.
        val rows = legacy.sql("SELECT * FROM users").query().listOfRows()
        transaction.executeWithoutResult { rows.forEach(::insert) }
        legacy.sql("SELECT id FROM miner_instances").query(String::class.java).list().filterNotNull()
            .forEach(::removeContainer)
        FILE_SUFFIXES.map { Path.of("$database$it") }.filter(Path::exists).forEach {
            it.moveTo(Path.of("$it.imported"), overwrite = true)
        }
        logger.info("Imported {} users from {}", rows.size, database)
    }

    private fun insert(user: Map<String, Any?>) {
        jdbc.sql(
            """
            INSERT INTO users (id, username, username_key, password_hash, role, created_at, max_invite_codes, token_version,
                discord_webhook)
            VALUES (:id, :username,
                (SELECT lower(:username) WHERE NOT EXISTS (SELECT 1 FROM users WHERE username_key = lower(:username))),
                :password_hash, upper(:role), :created_at, coalesce(:max_invite_codes, 2),
                coalesce(:token_version, 0), :discord_webhook)""",
        )
            .param("id", user["id"])
            .param("username", user["username"])
            .param("password_hash", user["password_hash"])
            .param("role", user["role"])
            .param("created_at", Timestamp.from(parseUtc(user["created_at"] as? String) ?: clock.instant()))
            .param("max_invite_codes", user["max_invite_codes"] as Int?)
            .param("token_version", user["token_version"] as Int?)
            .param("discord_webhook", user["discord_webhook"] as String?)
            .update()
    }

    private fun removeContainer(instanceId: String) = try {
        docker.remove(Instance.containerName(instanceId))
    } catch (e: DockerException) {
        logger.warn("Could not remove the container of the old bot {}: {}", instanceId, e.message)
    }

    private companion object {
        val FILE_SUFFIXES = listOf("", "-wal", "-shm")
    }
}
