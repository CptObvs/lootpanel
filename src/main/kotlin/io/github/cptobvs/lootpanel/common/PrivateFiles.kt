package io.github.cptobvs.lootpanel.common

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.createParentDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.writeText

/** Write a file that only the owner can read, replacing an existing one. */
fun Path.writePrivateText(text: String) = createPrivateFile().writeText(text)

/** Create an empty file that only the owner can read, replacing an existing one. */
fun Path.createPrivateFile(): Path {
    createParentDirectories()
    deleteIfExists()
    return Files.createFile(
        this,
        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
    )
}
