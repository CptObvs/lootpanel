package io.github.cptobvs.lootpanel.docker

import io.github.cptobvs.lootpanel.FakeDockerClient
import io.github.cptobvs.lootpanel.IntegrationTest
import io.github.cptobvs.lootpanel.eventually
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tools.jackson.module.kotlin.jacksonMapperBuilder
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CountDownLatch
import kotlin.io.path.createDirectories
import kotlin.io.path.createSymbolicLinkPointingTo
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.setLastModifiedTime
import kotlin.io.path.writeText
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The backend's side and the guard's side of the socket, with a fake Docker behind them. */
class GuardTest : IntegrationTest() {
    private val json = jacksonMapperBuilder().build()
    private val socket = Files.createTempDirectory("guard").resolve("guard.sock")
    private lateinit var server: GuardServer
    private val guard = GuardClient(socket, json)
    private val name = "miner-297d2fd0-b859-4ee9-a785-426e378c97ce"
    private val image get() = properties.bots.images.kickDrops
    private val spec
        get() = ContainerSpec(
            name = name,
            image = image,
            environment = mapOf("TZ" to "Europe/Berlin"),
            folders = listOf(BotFolder("data", "/data")),
            files = listOf(BotFile("config.json", "/config.json", "{}\n")),
            publishedPort = PublishedPort(properties.bots.firstPort, 80),
        )

    @BeforeEach
    fun start() = start(docker)

    private fun start(client: DockerClient) {
        server = GuardServer(socket, client, json)
        server.allow(BotFolders(properties.instancesDir).owner().uid)
        Thread.ofVirtual().start(server::serve)
    }

    @AfterEach
    fun stop() = server.close()

    @Test
    fun `passes everything on`() {
        assertEquals("29.0", guard.version())
        assertNull(guard.findImage(image))
        guard.pull(image)
        assertEquals(LocalImage("first", Instant.EPOCH, null), guard.findImage(image))
        guard.run(spec)
        assertEquals(spec, docker.specs[name])
        assertEquals(setOf(name), guard.containerNames())
        assertEquals(ContainerPhase.RUNNING, guard.inspect(listOf(name)).getValue(name).phase)
        assertEquals(1024, guard.stats(listOf(name)).getValue(name).memoryBytes)
        docker.output[name] = listOf("one", "zwei – ü", "three")
        guard.logs(name, tail = 2, follow = false).use {
            assertEquals(listOf("zwei – ü", "three"), it.lines.toList())
        }
        val folder = properties.instancesDir.resolve(name.removePrefix("miner-"))
        assertEquals("{}\n", folder.resolve("config.json").readText())
        assertEquals(3, guard.folderSize(name))
        assertNull(guard.readDropHistory(name))
        folder.resolve("data/drop_history.json").writeText("[]")
        assertEquals("[]", guard.readDropHistory(name))
        guard.stop(name)
        guard.remove(name)
        guard.setFolderAside(name)
        guard.deleteOldFolders()
        guard.deleteOldPanelImages()
        assertFalse(folder.exists())
        assertEquals(5, guard.setAsideBytes())
        guard.run(spec)
        assertEquals("[]", guard.readDropHistory(name))
        guard.deleteFolder(name)
        assertFalse(folder.exists())
        docker.daemonError = "daemon is down"
        assertEquals("daemon is down", assertFailsWith<DockerException> { guard.version() }.message)
    }

    @Test
    fun `stops reading a log when nobody listens any more`() {
        server.close()
        val closed = CountDownLatch(1)
        val quiet = object : ContainerLog {
            override val lines = sequence {
                yield("first")
                closed.await()
            }

            override fun close() = closed.countDown()
        }
        start(object : DockerClient by FakeDockerClient(properties) {
            override fun logs(name: String, tail: Int?, follow: Boolean) = quiet
        })
        guard.logs(name, tail = null, follow = true).use { assertEquals("first", it.lines.first()) }
        eventually { assertEquals(0, closed.count) }
    }

    @Test
    fun `survives nonsense`() {
        SocketChannel.open(UnixDomainSocketAddress.of(socket)).use {
            it.writeText("GET /containers/json HTTP/1.1\n")
            assertContains(Channels.newInputStream(it).readLimitedLine().decodeToString(), "invalid")
        }
        assertEquals("29.0", guard.version())
    }

    @Test
    fun `empties browser caches but keeps logins and never follows links`() {
        val folders = BotFolders(properties.instancesDir)
        val browser = folders.of(name).resolve("data/browser")
        val outside = Files.createTempDirectory("outside")
        val other = outside.resolve("Cache/file").apply { parent.createDirectories() }.apply { writeText("x") }
        val cached = listOf("epic/Default/Cache/a", "epic/Default/Code Cache/js/b", "epic/component_crx_cache/c")
            .map(browser::resolve)
        val login = browser.resolve("epic/Default/Cookies")
        cached.plusElement(login).forEach { it.apply { parent.createDirectories() }.writeText("x") }
        browser.resolve("gog").createDirectories().resolve("Default").createSymbolicLinkPointingTo(outside)
        browser.resolve("steam").createSymbolicLinkPointingTo(outside)
        folders.deleteCaches(name)
        assertTrue(cached.none { it.exists() })
        assertTrue(login.exists())
        assertTrue(other.exists())

        folders.delete(name)
        folders.deleteCaches(name)
    }

    @Test
    fun `allows only bots`() {
        val rules = DockerRules(properties.bots)
        rules.checkSpec(spec)
        listOf(
            spec.copy(name = "lootpanel-db-1"),
            spec.copy(name = "$name/../../x"),
            spec.copy(image = "alpine"),
            spec.copy(image = "--privileged"),
            spec.copy(folders = listOf(BotFolder("..", "/data"))),
            spec.copy(folders = listOf(BotFolder("/etc", "/data"))),
            spec.copy(folders = listOf(BotFolder("data", "/data:shared"))),
            spec.copy(files = listOf(BotFile("a/../../b", "/data", ""))),
            spec.copy(temporaryFolders = listOf("/tmp:exec")),
            spec.copy(environment = mapOf("A=B" to "")),
            spec.copy(publishedPort = PublishedPort(22, 80)),
        ).forEach { assertFailsWith<DockerException>("$it") { rules.checkSpec(it) } }
        assertFailsWith<DockerException> { rules.checkBotImage("lootpanel") }
    }

    @Test
    fun `gives bots no rights, whatever they ask for`() {
        val folder = properties.instancesDir.resolve("bot")
        val command = argumentsOf(spec.copy(command = listOf("--privileged")))
        // Behind the image, it is an argument of the bot and not of Docker.
        assertEquals(listOf(image, "--privileged"), command.takeLast(2))
        assertEquals("ALL", command[command.indexOf("--cap-drop") + 1])
        assertFalse("--cap-add" in command)
        assertEquals("10001:10001", command[command.indexOf("--user") + 1])
        assertEquals(name, command[command.indexOf("--network") + 1])
        assertContains(command, "$folder/config.json:/config.json:ro")
    }

    private fun argumentsOf(spec: ContainerSpec): List<String> {
        val user = DockerRules(properties.bots).userOf(spec, BotUser(10001, 10001))
        return DockerRunArguments.of(spec, properties.instancesDir.resolve("bot"), user, properties.bots)
    }

    @Test
    fun `only the drops miner is root, with the least possible rights`() {
        val command = argumentsOf(spec.copy(image = properties.bots.images.twitchDrops))
        assertEquals("0:0", command[command.indexOf("--user") + 1])
        assertEquals("ALL", command[command.indexOf("--cap-drop") + 1])
        assertContains(command, "no-new-privileges")
        val added = command.zipWithNext().filter { it.first == "--cap-add" }.map { it.second }
        assertEquals(listOf("CHOWN", "DAC_OVERRIDE", "KILL", "SETGID", "SETUID"), added)
        with(properties.bots.images) {
            listOf(kickDrops, twitchPoints, games, steam).forEach {
                assertFalse("--cap-add" in argumentsOf(spec.copy(image = it)))
            }
        }
    }

    @Test
    fun `deletes folders that were set aside only after a while`() {
        val folders = BotFolders(properties.instancesDir)
        val folder = folders.of(name).createDirectories()
        folder.setLastModifiedTime(FileTime.from(Instant.EPOCH))
        folders.setAside(name)
        folders.deleteOld()
        val aside = properties.instancesDir.resolve(".removed").resolve(folder.name)
        assertTrue(aside.exists())
        aside.setLastModifiedTime(FileTime.from(Instant.now() - Duration.ofDays(31)))
        folders.deleteOld()
        assertFalse(aside.exists())
    }

    @Test
    fun `does not read a link in the place of the drops`() {
        val folders = BotFolders(properties.instancesDir)
        val secret = Files.createTempFile("secret", "").apply { writeText("[]") }
        val data = folders.of(name).resolve("data").createDirectories()
        data.resolve("drop_history.json").apply { deleteIfExists() }.createSymbolicLinkPointingTo(secret)
        assertNull(folders.readDropHistory(name))
        folders.delete(name)
        assertTrue(secret.exists())
    }

    @Test
    fun `does not mount a link to another folder`() {
        val other = Files.createTempDirectory("other")
        val folder = properties.instancesDir.resolve(name.removePrefix("miner-")).createDirectories()
        folder.resolve("data").createSymbolicLinkPointingTo(other)
        val folders = BotFolders(properties.instancesDir)
        assertFailsWith<DockerException> { folders.prepare(spec, folders.owner()) }
        folders.delete(name)
        assertTrue(other.exists())
    }
}
