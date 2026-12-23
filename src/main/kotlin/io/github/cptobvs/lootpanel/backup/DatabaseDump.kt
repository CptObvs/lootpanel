package io.github.cptobvs.lootpanel.backup

import io.github.cptobvs.lootpanel.common.CommandException
import io.github.cptobvs.lootpanel.common.runCommand
import io.github.cptobvs.lootpanel.config.AppProperties
import org.springframework.stereotype.Component
import java.nio.file.Path
import java.time.Duration

class DumpException(message: String) : RuntimeException(message)

/** Copies the whole database to a file and back. */
interface DatabaseDump {
    fun save(target: Path)

    /** Replace everything in the database. Changes nothing if it fails. */
    fun restore(source: Path)
}

/** Uses the programs that come with PostgreSQL. */
@Component
class PostgresDump(properties: AppProperties) : DatabaseDump {
    private val database = properties.database

    override fun save(target: Path) = run("pg_dump", "--no-owner", "--no-privileges", "--file=$target")

    /** Empties the schema first, because the backup may be from a version with fewer tables. */
    override fun restore(source: Path) = run(
        "psql",
        "--no-psqlrc",
        "--quiet",
        "--single-transaction",
        "--set=ON_ERROR_STOP=1",
        "--command=DROP SCHEMA public CASCADE",
        "--command=CREATE SCHEMA public",
        "--file=$source",
    )

    private fun run(vararg command: String) {
        val environment = mapOf(
            "PGHOST" to database.host,
            "PGPORT" to database.port.toString(),
            "PGDATABASE" to database.name,
            "PGUSER" to database.username,
            "PGPASSWORD" to database.password,
        )
        val result = try {
            runCommand(command.asList(), TIMEOUT, environment)
        } catch (e: CommandException) {
            throw DumpException(e.message.orEmpty())
        }
        if (!result.successful) throw DumpException(result.errors)
    }

    private companion object {
        val TIMEOUT: Duration = Duration.ofMinutes(5)
    }
}
