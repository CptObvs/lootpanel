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

    /**
     * Replace everything in the database. Changes nothing if it fails.
     * Afterwards all users have to log in again and all bots count as stopped.
     */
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
        *AFTER_RESTORE.map { "--command=$it" }.toTypedArray(),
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

    companion object {
        private val TIMEOUT: Duration = Duration.ofMinutes(5)

        /** Logins and running bots from the time of the backup must not come back. Works with tables of any version. */
        val AFTER_RESTORE = listOf(
            // Higher than any version that was ever part of a token.
            "UPDATE public.users SET token_version = extract(epoch FROM now())::integer",
            "UPDATE public.miner_instances SET status = 'STOPPED', port = NULL",
            resetIfExists("waits_for_drops", "false"),
            resetIfExists("retry_at", "NULL"),
        )

        /** Backups of older versions do not have all columns. */
        private fun resetIfExists(column: String, value: String) =
            "DO 'BEGIN UPDATE public.miner_instances SET $column = $value; " +
                "EXCEPTION WHEN undefined_column THEN NULL; END'"
    }
}
