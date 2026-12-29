package io.github.cptobvs.lootpanel.docker

import io.github.cptobvs.lootpanel.bot.BotFiles
import io.github.cptobvs.lootpanel.bot.GameStore
import io.github.cptobvs.lootpanel.instance.Instance
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.nio.file.attribute.PosixFilePermissions
import java.time.Duration
import java.time.Instant
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.moveTo
import kotlin.io.path.name
import kotlin.io.path.setLastModifiedTime
import kotlin.io.path.writeText

/** Numeric user and group of a container and its files. */
data class BotUser(val uid: Int, val gid: Int) {
    override fun toString() = "$uid:$gid"

    companion object {
        val ROOT = BotUser(0, 0)
    }
}

/** Creates and deletes the folders of bots. Bots can write to them, so links in there are never followed. */
@OptIn(ExperimentalPathApi::class)
class BotFolders(private val instancesDir: Path) {
    private val removedDir = instancesDir.resolve(".removed")

    fun of(containerName: String): Path = instancesDir.resolve(containerName.removePrefix(Instance.CONTAINER_PREFIX))

    private fun asideOf(containerName: String): Path = removedDir.resolve(of(containerName).name)

    /** The owner of the data folder, which is also the user of the backend. */
    fun owner() = instancesDir.parent.let { BotUser(it.attribute("uid"), it.attribute("gid")) }

    /** Only while the bot is not running. */
    fun prepare(spec: ContainerSpec, user: BotUser) = translateErrors("prepare the folder of the bot") {
        val folder = of(spec.name)
        val aside = asideOf(spec.name)
        if (!folder.exists() && aside.exists()) aside.moveTo(folder)
        folder.createDirectories()
        spec.folders.map { folder.resolve(it.name) }.forEach {
            if (!it.exists(NOFOLLOW_LINKS)) it.createDirectories()
            if (!it.isDirectory(NOFOLLOW_LINKS)) throw DockerException("$it is not a folder")
            handOver(it, user)
            // The drops miner insists on it, so that its browser cannot read the login.
            if (user == BotUser.ROOT) Files.setPosixFilePermissions(it, OWNER_ONLY)
        }
        spec.files.forEach { file ->
            // Replaced instead of overwritten, because an older version may have left something else there.
            folder.resolve(file.name).also(Path::deleteIfExists).writeText(file.content)
        }
    }

    /**
     * Whatever browsers load again when they need it. Logins and settings stay. Only while the bot is not running,
     * and never through a link.
     */
    fun deleteCaches(containerName: String) = translateErrors("empty the browser cache of the bot") {
        val browsers = of(containerName).resolve(BotFiles.DATA_DIRECTORY).resolve("browser")
        if (browsers.isRealFolder() && browsers.parent.isRealFolder()) {
            // Not a list of the folder, as the bot decides how much is in there.
            val profiles = GameStore.entries.map { browsers.resolve(it.browserProfile) }
            profiles.filter { it.isRealFolder() }.forEach { profile ->
                val caches = PROFILE_CACHES.map(profile::resolve) +
                    PAGE_CACHES.map(profile.resolve("Default")::resolve)
                caches.filter { it.isRealFolder() && it.parent.isRealFolder() }.forEach(::deleteCache)
            }
        }
    }

    private fun deleteCache(folder: Path) = try {
        folder.deleteRecursively()
    } catch (_: StackOverflowError) {
        throw DockerException("The browser cache $folder is nested too deeply")
    }

    private fun Path.isRealFolder() = isDirectory(NOFOLLOW_LINKS)

    fun delete(containerName: String) = translateErrors("delete the folder of the bot") {
        of(containerName).deleteRecursively()
    }

    fun setAside(containerName: String) = translateErrors("move the folder of the bot") {
        val folder = of(containerName)
        if (folder.exists()) {
            // From now on, the time tells when it was set aside.
            folder.setLastModifiedTime(FileTime.from(Instant.now()))
            val target = asideOf(containerName)
            target.parent.createDirectories()
            target.deleteRecursively()
            folder.moveTo(target)
        }
    }

    fun deleteOld() = translateErrors("delete old folders") {
        if (removedDir.exists()) {
            val end = Instant.now() - KEEP_REMOVED
            removedDir.listDirectoryEntries().filter { it.getLastModifiedTime().toInstant() < end }
                .forEach { it.deleteRecursively() }
        }
    }

    fun setAsideBytes() = sizeOf(removedDir)

    fun sizeOf(containerName: String) = sizeOf(of(containerName))

    /** Null if there is none that can be read. */
    fun readDropHistory(containerName: String): String? =
        BotFiles.readLimited(of(containerName).resolve(BotFiles.DATA_DIRECTORY).resolve(DROP_HISTORY))
            ?.toString(Charsets.UTF_8)

    /** Bots may write meanwhile, so files can vanish. */
    private fun sizeOf(folder: Path): Long {
        var bytes = 0L
        if (!folder.exists()) return bytes
        val visitor = object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                bytes += attributes.size()
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, error: IOException) = FileVisitResult.CONTINUE

            override fun postVisitDirectory(dir: Path, error: IOException?) = FileVisitResult.CONTINUE
        }
        Files.walkFileTree(folder, visitor)
        return bytes
    }

    /** The files may belong to another user since an earlier version. Only root can change that. */
    private fun handOver(folder: Path, user: BotUser) {
        if (System.getProperty("user.name") != "root") return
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

    private fun translateErrors(what: String, action: () -> Unit) = try {
        action()
    } catch (e: IOException) {
        throw DockerException("Could not $what: ${e.message}")
    }

    private companion object {
        /** Models and add-ons that Chromium downloads for itself. */
        val PROFILE_CACHES =
            listOf("optimization_guide_model_store", "component_crx_cache", "WasmTtsEngine", "OnDeviceHeadSuggestModel")
        val PAGE_CACHES = listOf("Cache", "Code Cache")
        const val DROP_HISTORY = "drop_history.json"
        val KEEP_REMOVED: Duration = Duration.ofDays(30)
        val OWNER_ONLY = PosixFilePermissions.fromString("rwx------")
    }
}
