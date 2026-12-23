package io.github.cptobvs.lootpanel.backup

import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.core.io.FileSystemResource
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Admin")
@RestController
@RequestMapping("/admin/backups")
class BackupController(private val backups: BackupService) {
    @GetMapping
    fun listBackups() = backups.list()

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createBackup() = backups.create()

    /** The backup as SQL. It contains password hashes and Discord webhooks. */
    @GetMapping("/{name}/download", produces = [MediaType.APPLICATION_OCTET_STREAM_VALUE])
    fun downloadBackup(
        @PathVariable name: String,
    ): ResponseEntity<FileSystemResource> {
        val attachment = ContentDisposition.attachment().filename(name).build()
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, attachment.toString())
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .body(FileSystemResource(backups.find(name)))
    }

    /** Replace the database with this backup. LootPanel restarts afterwards. */
    @PostMapping("/{name}/restore")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun restoreBackup(
        @PathVariable name: String,
    ) = backups.restore(name)

    @DeleteMapping("/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteBackup(
        @PathVariable name: String,
    ) = backups.delete(name)
}
