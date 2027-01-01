package io.github.cptobvs.lootpanel

import io.github.cptobvs.lootpanel.backup.DatabaseDump
import io.github.cptobvs.lootpanel.backup.PanelRestart
import io.github.cptobvs.lootpanel.config.AppProperties
import io.github.cptobvs.lootpanel.instance.Instance
import io.github.cptobvs.lootpanel.instance.InstanceRepository
import io.github.cptobvs.lootpanel.notification.DiscordClient
import io.github.cptobvs.lootpanel.notification.PushClient
import io.github.cptobvs.lootpanel.notification.PushResult
import io.github.cptobvs.lootpanel.notification.PushSubscription
import io.github.cptobvs.lootpanel.security.TokenService
import io.github.cptobvs.lootpanel.user.User
import io.github.cptobvs.lootpanel.user.UserRepository
import io.github.cptobvs.lootpanel.user.UserRole
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.request
import org.testcontainers.postgresql.PostgreSQLContainer
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.name
import kotlin.io.path.writeText

/** Tests through the HTTP API with a real database, but without Docker and Discord. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(IntegrationTest.Fakes::class)
abstract class IntegrationTest {
    @Autowired lateinit var mvc: MockMvc

    @Autowired lateinit var docker: FakeDockerClient

    @Autowired lateinit var discord: FakeDiscordClient

    @Autowired lateinit var push: FakePushClient

    @Autowired lateinit var dump: FakeDump

    @Autowired lateinit var users: UserRepository

    @Autowired lateinit var instances: InstanceRepository

    @Autowired lateinit var tokens: TokenService

    @Autowired lateinit var passwordEncoder: PasswordEncoder

    @Autowired lateinit var properties: AppProperties

    @Autowired lateinit var jdbc: JdbcClient

    @BeforeEach
    fun cleanUp() {
        listOf(
            "account_requests",
            "claimed_games",
            "miner_instances",
            "registration_codes",
            "banned_ips",
            "users",
        ).forEach {
            jdbc.sql("DELETE FROM $it").update()
        }
        jdbc.sql(DEFAULT_SETTINGS).update()
        docker.reset()
        dump.restored.clear()
        discord.messages.clear()
        push.reset()
    }

    protected fun createUser(name: String, role: UserRole = UserRole.USER): User =
        users.save(User(name, passwordEncoder.encode(PASSWORD)!!, role, Instant.now()))

    protected fun call(method: HttpMethod, path: String, user: User?, body: String? = null): ResultActionsDsl =
        mvc.request(method, path) {
            if (user != null) headers { setBearerAuth(tokens.createAccessToken(users.findById(user.id).orElseThrow())) }
            if (body != null) {
                contentType = MediaType.APPLICATION_JSON
                content = body
            }
        }

    protected fun get(path: String, user: User?) = call(HttpMethod.GET, path, user)

    protected fun post(path: String, user: User?, body: String? = null) = call(HttpMethod.POST, path, user, body)

    protected fun patch(path: String, user: User?, body: String) = call(HttpMethod.PATCH, path, user, body)

    protected fun put(path: String, user: User?, body: String) = call(HttpMethod.PUT, path, user, body)

    protected fun delete(path: String, user: User?) = call(HttpMethod.DELETE, path, user)

    protected fun reload(instance: Instance): Instance = instances.findByIdOrNull(instance.id)!!

    @TestConfiguration
    class Fakes {
        @Bean
        @Primary
        fun fakeDocker(properties: AppProperties) = FakeDockerClient(properties)

        @Bean
        @Primary
        fun fakeDiscord() = FakeDiscordClient()

        @Bean
        @Primary
        fun fakePush() = FakePushClient()

        @Bean
        @Primary
        fun fakeDump() = FakeDump()
    }

    /** Writes a file that only names the database, because its programs are not installed everywhere. */
    class FakeDump :
        DatabaseDump,
        PanelRestart {
        val restored = CopyOnWriteArrayList<String>()
        var restarts = 0

        override fun save(target: Path) = target.writeText("-- backup")

        override fun restore(source: Path) {
            restored += source.name
        }

        override fun restart() {
            restarts++
        }
    }

    class FakeDiscordClient : DiscordClient {
        val messages = CopyOnWriteArrayList<String>()

        override fun send(webhookUrl: String, text: String) = messages.add(text)
    }

    class FakePushClient : PushClient {
        val messages = CopyOnWriteArrayList<String>()

        @Volatile var result = PushResult.SENT

        fun reset() {
            messages.clear()
            result = PushResult.SENT
        }

        override fun send(subscription: PushSubscription, message: ByteArray): PushResult {
            messages += message.decodeToString()
            return result
        }
    }

    companion object {
        const val PASSWORD = "correct horse"
        const val UI_PORT = 8443
        private const val DEFAULT_SETTINGS = """
            UPDATE panel_settings SET max_bots_per_user = 5, bot_memory_megabytes = 2048, bot_runtime_days = 30, games_interval_hours = 12,
                games_daily_at = '19:30', restart_outdated_bots = false,
                backups_to_keep = 7, country_lookup = false"""

        /** One for all tests, because it takes seconds to start. Testcontainers removes it at the end. */
        @JvmField
        @ServiceConnection
        val DATABASE = PostgreSQLContainer("postgres:18-alpine").apply { start() }

        @JvmStatic
        @DynamicPropertySource
        fun useTemporaryFolder(registry: DynamicPropertyRegistry) {
            val folder = Files.createTempDirectory("lootpanel").toString()
            registry.add("app.data-dir") { folder }
            // Tests run in several processes at once, and some open the port of a bot themselves.
            val worker = System.getProperty("org.gradle.test.worker")?.toInt() ?: 0
            registry.add("app.bots.first-port") { 5000 + worker % 100 * 100 }
            // Tests call the monitor themselves.
            registry.add("app.bots.monitor-interval") { "1h" }
            registry.add("app.bots.kick-interval") { "1h" }
            registry.add("app.bots.live-interval") { "1h" }
            registry.add("app.shop-link-interval") { "1h" }
            registry.add("app.bots.sleep-interval") { "1h" }
            registry.add("app.bots.store-interval") { "1h" }
            registry.add("app.bots.shared-games-interval") { "1h" }
            registry.add("app.bot-ui.port") { UI_PORT }
        }
    }
}

/** Wait for something that happens in the background. */
fun eventually(assertion: () -> Unit) {
    val end = System.nanoTime() + 5_000_000_000
    while (true) {
        try {
            return assertion()
        } catch (e: Throwable) {
            if (System.nanoTime() > end) throw e
            Thread.sleep(20)
        }
    }
}
