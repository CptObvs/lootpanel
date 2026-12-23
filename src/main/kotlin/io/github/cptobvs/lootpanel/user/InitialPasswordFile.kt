package io.github.cptobvs.lootpanel.user

import io.github.cptobvs.lootpanel.common.writePrivateText
import io.github.cptobvs.lootpanel.config.AppProperties
import org.springframework.stereotype.Component
import java.nio.file.Path
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.readText

/** Hands a generated password over to the server's owner. Logs are kept and passed on too easily. */
@Component
class InitialPasswordFile(properties: AppProperties) {
    val path: Path = properties.dataDir.resolve("initial-password.txt")

    fun store(password: String) = path.writePrivateText("$password\n")

    /** Remove the file once its password is no longer valid. */
    fun deleteIfContains(password: String) {
        if (path.exists() && path.readText().trim() == password) path.deleteExisting()
    }
}
