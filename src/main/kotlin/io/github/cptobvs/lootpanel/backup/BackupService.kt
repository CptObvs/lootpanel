package io.github.cptobvs.lootpanel.backup

import java.nio.file.Path
import java.time.Instant

/** Copies of the database, which holds everything but the bots' own files. */
interface BackupService {
    /** Newest first. */
    fun list(): List<BackupResponse>

    fun create(): BackupResponse

    fun find(name: String): Path

    fun delete(name: String)

    /** Replace the database with a backup and restart LootPanel. The current state is saved before. */
    fun restore(name: String)

    fun lastCreatedAt(): Instant?
}

data class BackupResponse(val name: String, val createdAt: Instant, val sizeBytes: Long)
