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
import java.time.Instant
import java.util.concurrent.CountDownLatch
import kotlin.io.path.createDirectories
import kotlin.io.path.createSymbolicLinkPointingTo
import kotlin.io.path.exists
import kotlin.io.path.readText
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
        server.allow(BotFolders(properties.instancesDir).user().uid)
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
        guard.stop(name)
        guard.remove(name)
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
        val command = DockerRunArguments.of(
            spec.copy(command = listOf("--privileged")),
            folder,
            "10001:10001",
            properties.bots,
        )
        // Behind the image, it is an argument of the bot and not of Docker.
        assertEquals(listOf(image, "--privileged"), command.takeLast(2))
        assertEquals("ALL", command[command.indexOf("--cap-drop") + 1])
        assertFalse("--cap-add" in command)
        assertEquals("10001:10001", command[command.indexOf("--user") + 1])
        assertEquals(BOT_NETWORK, command[command.indexOf("--network") + 1])
        assertContains(command, "$folder/config.json:/config.json:ro")
    }

    @Test
    fun `does not mount a link to another folder`() {
        val other = Files.createTempDirectory("other")
        val folder = properties.instancesDir.resolve(name.removePrefix("miner-")).createDirectories()
        folder.resolve("data").createSymbolicLinkPointingTo(other)
        val folders = BotFolders(properties.instancesDir)
        assertFailsWith<DockerException> { folders.prepare(spec) }
        folders.delete(name)
        assertTrue(other.exists())
    }
}
