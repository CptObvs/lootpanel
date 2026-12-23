package io.github.cptobvs.lootpanel.docker

import io.github.cptobvs.lootpanel.instance.Instance
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.writeText

/** Creates and deletes the folders of bots. Bots can write to them, so links in there are never followed. */
class BotFolders(private val instancesDir: Path) {
    fun of(containerName: String): Path = instancesDir.resolve(containerName.removePrefix(Instance.CONTAINER_PREFIX))

    /** Bots run as the owner of the data folder, which is also the user of the backend. */
    fun user() = instancesDir.parent.let { Owner(it.attribute("uid"), it.attribute("gid")) }

    /** Only while the bot is not running. */
    fun prepare(spec: ContainerSpec) {
        try {
            val folder = of(spec.name).createDirectories()
            val user = user()
            spec.folders.map { folder.resolve(it.name) }.forEach {
                if (!it.exists(NOFOLLOW_LINKS)) it.createDirectories()
                if (!it.isDirectory(NOFOLLOW_LINKS)) throw DockerException("$it is not a folder")
                handOver(it, user)
            }
            spec.files.forEach { file ->
                // Replaced instead of overwritten, because an older version may have left something else there.
                folder.resolve(file.name).also(Path::deleteIfExists).writeText(file.content)
            }
        } catch (e: IOException) {
            throw DockerException("Could not prepare the folder of the bot: ${e.message}")
        }
    }

    @OptIn(ExperimentalPathApi::class)
    fun delete(containerName: String) = try {
        of(containerName).deleteRecursively()
    } catch (e: IOException) {
        throw DockerException("Could not delete the folder of the bot: ${e.message}")
    }

    /** Bots of earlier versions were root, and so are their files. */
    private fun handOver(folder: Path, user: Owner) {
        val visitor = object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attributes: BasicFileAttributes) = change(dir)

            override fun visitFile(file: Path, attributes: BasicFileAttributes) = change(file)

            private fun change(path: Path): FileVisitResult {
                if (path.attribute("uid") != user.uid) {
                    Files.setAttribute(path, "unix:uid", user.uid, NOFOLLOW_LINKS)
                    Files.setAttribute(path, "unix:gid", user.gid, NOFOLLOW_LINKS)
                }
                return FileVisitResult.CONTINUE
            }
        }
        Files.walkFileTree(folder, visitor)
    }

    private fun Path.attribute(name: String) = Files.getAttribute(this, "unix:$name", NOFOLLOW_LINKS) as Int

    data class Owner(val uid: Int, val gid: Int) {
        override fun toString() = "$uid:$gid"
    }
}
