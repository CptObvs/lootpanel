package io.github.cptobvs.lootpanel.proxy

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream
import kotlin.random.Random
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BotUiHttpTest : BotUiIntegrationTest() {
    private class Received(exchange: HttpExchange) {
        val method: String = exchange.requestMethod
        val uri: URI = exchange.requestURI
        val headers = exchange.requestHeaders.toMap()
        val body: ByteArray = exchange.requestBody.readAllBytes()

        fun header(name: String) = headers[name]?.single()
    }

    private val received = CopyOnWriteArrayList<Received>()
    private var answer: (HttpExchange) -> Unit = { it.answer("{}", "Content-Type" to "application/json") }
    private val bot = startBot()

    @BeforeEach
    fun registerBot() {
        botPorts["one"] = bot.address.port
    }

    @AfterEach
    fun stopBot() = bot.stop(0)

    @Test
    fun `session cookie opens the UI of one instance only`() {
        botPorts["two"] = bot.address.port
        val session =
            post("/api/instances/one/ui-session", "Authorization" to "Bearer ${FakeTokenService.ACCESS_TOKEN}")
        val link = "/api/instances/one/ui-login?ticket=${FakeTokenService.uiTicket("one")}"
        assertEquals("""{"url":"http://$panelHost$link"}""", session.text())
        assertNull(session.header("Set-Cookie"))

        assertEquals(401, get("/api/instances/one/ui-login?ticket=invalid").statusCode())
        val login = get(link)
        assertEquals(302, login.statusCode())
        assertEquals("$UI/?scale=true", login.header("Location"))
        val cookie = login.header("Set-Cookie")!!
        assertEquals("$UI_COOKIE; Path=$UI; HttpOnly; SameSite=Strict", cookie)

        val token = "Cookie" to cookie.substringBefore(";")
        assertEquals(200, get("$UI/", token).statusCode())
        assertEquals(401, get("/api/instances/two/ui/", token).statusCode())
    }

    @Test
    fun `session cookie is secure behind a TLS proxy`() {
        val session = post(
            "/api/instances/one/ui-session",
            "Authorization" to "Bearer ${FakeTokenService.ACCESS_TOKEN}",
            "X-Forwarded-Proto" to "https",
        )
        assertContains(session.text(), "https://$panelHost/")
        val link = "/api/instances/one/ui-login?ticket=${FakeTokenService.uiTicket("one")}"
        assertContains(get(link, "X-Forwarded-Proto" to "https").header("Set-Cookie")!!, "; Secure")
    }

    @Test
    fun `session needs a login and a UI that the user may open`() {
        assertEquals(401, post("/api/instances/one/ui-session", "Cookie" to UI_COOKIE).statusCode())
        val missing =
            post("/api/instances/missing/ui-session", "Authorization" to "Bearer ${FakeTokenService.ACCESS_TOKEN}")
        assertEquals(404, missing.statusCode())
        assertEquals(
            404,
            get("/api/instances/missing/ui-login?ticket=${FakeTokenService.uiTicket("missing")}").statusCode(),
        )
    }

    @Test
    fun `UI only accepts its cookie`() {
        val responses = listOf(
            get("$UI/", "Accept" to "text/html"),
            get("$UI/", "Cookie" to "${BotUiAccess.COOKIE_NAME}=invalid"),
            get("$UI/", "Authorization" to "Bearer ${FakeTokenService.ACCESS_TOKEN}"),
            get("$UI/?token=${FakeTokenService.uiToken("one")}"),
        )
        responses.forEach {
            assertEquals(401, it.statusCode())
            assertContains(it.text(), "Open it again from the panel")
        }
        assertTrue(received.isEmpty())
    }

    @Test
    fun `access of the user is checked with every request`() {
        botPorts.clear()
        assertEquals(404, getUi("/").statusCode())
    }

    @Test
    fun `missing trailing slash is added`() {
        val response = getUi("?scale=true")
        assertEquals(302, response.statusCode())
        assertEquals("$UI/?scale=true", response.header("Location"))
    }

    @Test
    fun `login in the UI works and its cookie stays below the UI`() {
        answer =
            { it.answer("ok", "Set-Cookie" to "tdm_session=secret; HttpOnly; Path=/; Domain=x.test; SameSite=Strict") }
        val response = post(
            "$UI/api/session/finish",
            "Cookie" to UI_COOKIE,
            "Origin" to "https://$panelHost",
            "X-Forwarded-Proto" to "https",
            "X-TDM-Request" to "1",
        )
        assertEquals("tdm_session=secret; HttpOnly; SameSite=Strict; path=$UI/; secure", response.header("Set-Cookie"))
        with(received.single()) {
            assertEquals("POST", method)
            assertEquals("127.0.0.1:${bot.address.port}", header("Host"))
            assertEquals("http://127.0.0.1:${bot.address.port}", header("Origin"))
            assertEquals("1", header("X-tdm-request"))
        }
    }

    @Test
    fun `credentials of the panel stay in the panel`() {
        getUi(
            "/",
            "Authorization" to "Bearer secret",
            "Cookie" to "other=private; tdm_session=mine",
            "X-Forwarded-For" to "1.2.3.4",
            "Forwarded" to "for=1.2.3.4",
            "X-Custom" to "kept",
        )
        with(received.single()) {
            assertEquals("tdm_session=mine", header("Cookie"))
            assertEquals("kept", header("X-custom"))
            assertTrue(headers.keys.none { it in setOf("Authorization", "Forwarded", "X-forwarded-for") })
        }
    }

    @Test
    fun `sessions of several bots do not mix`() {
        answer = { it.answer("ok", "Set-Cookie" to "tdm_session=secret") }
        getUi("/")
        getUi("/")
        assertNull(received.last().header("Cookie"))
    }

    @ParameterizedTest
    @ValueSource(strings = [FOREIGN_ORIGIN, "null", "http://localhost", "http://localhost:1"])
    fun `other origins are rejected`(origin: String) {
        assertEquals(403, post("$UI/api/session/finish", "Cookie" to UI_COOKIE, "Origin" to origin).statusCode())
        assertTrue(received.isEmpty())
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "$UI/../../two/ui/", "$UI/..%2f..%2ftwo", "$UI/%2e%2e/%2e%2e/two/ui/", "$UI/a%5c..%5cb", "$UI/..;/x",
            "http://other.test$UI/", "$UI//other.test/",
        ],
    )
    fun `paths cannot leave the UI`(path: String) {
        assertContains(sendRaw(path), "HTTP/1.1 400")
        assertTrue(received.isEmpty())
    }

    @Test
    fun `absolute and odd URLs always end at the bot`() {
        sendRaw("http://$panelHost$UI/page")
        sendRaw("$UI/@other.test:80/")
        assertEquals(listOf("/page", "/@other.test:80/"), received.map { it.uri.toString() })
    }

    @Test
    fun `query is passed on unchanged and redirects stay in the UI`() {
        answer = { it.answer("", "Location" to "/login?next=%2F", status = 303) }
        val response = getUi("/a%20b?value=a%26b%2Bc%2F&value=other+value")
        assertEquals("/a%20b?value=a%26b%2Bc%2F&value=other+value", received.single().uri.toString())
        assertEquals(303, response.statusCode())
        assertEquals("$UI/login?next=%2F", response.header("Location"))
    }

    @Test
    fun `absolute redirect of the bot stays in the UI`() {
        answer = { it.answer("", "Location" to "http://127.0.0.1:${bot.address.port}/login", status = 302) }
        assertEquals("$UI/login", getUi("/").header("Location"))
    }

    @Test
    fun `page is rewritten and its policy allows the shim`() {
        val html = """<html><head><script src="/static/auth.js"></script></head><a href="//cdn.test/a">CDN</a></html>"""
        val policy = "default-src 'self'; script-src 'self' https://cdn.socket.io; img-src *"
        answer = {
            it.answer(
                gzip(html),
                "Content-Type" to "text/html",
                "Content-Encoding" to "gzip",
                "ETag" to "old",
                "Content-Security-Policy" to policy,
            )
        }
        val response = getUi("/")
        val page = response.text()
        assertTrue(page.indexOf("window.__botUiUrl") in 0..<page.indexOf("/static/auth.js"))
        assertContains(page, """src="$UI/static/auth.js"""")
        assertContains(page, """href="//cdn.test/a"""")
        listOf("Content-Encoding", "ETag").forEach { assertNull(response.header(it)) }
        assertEquals("no-store", response.header("Cache-Control"))
        assertEquals("text/html;charset=utf-8", response.header("Content-Type")?.replace(" ", "")?.lowercase())

        val shim = page.substringAfter("<script>").substringBefore("</script>")
        val hash = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(shim.toByteArray()))
        assertEquals(
            "default-src 'self'; script-src 'sha256-$hash' 'self' https://cdn.socket.io; img-src *",
            response.header("Content-Security-Policy"),
        )
    }

    @Test
    fun `too large page is an error without headers of the bot`() {
        answer = { it.answer(ByteArray(17 * 1024 * 1024), "Content-Type" to "text/html", "Set-Cookie" to "a=b") }
        val response = getUi("/")
        assertEquals(502, response.statusCode())
        assertNull(response.header("Set-Cookie"))
    }

    @Test
    fun `files are passed on unchanged`() {
        val file = Random(1).nextBytes(3_000_000)
        answer = { it.answer(file, "Content-Type" to "image/png", "ETag" to "tag") }
        val response = getUi("/image.png")
        assertContentEquals(file, response.body())
        assertEquals("${file.size}", response.header("Content-Length"))
        assertEquals("tag", response.header("ETag"))
    }

    @Test
    fun `errors and headers of the bot are passed on`() {
        answer = { it.answer("nope", "Content-Type" to "text/plain", status = 418) }
        val response = getUi("/")
        assertEquals(418, response.statusCode())
        assertEquals("nope", response.text())
    }

    @Test
    fun `events arrive while the response is still open`() {
        val finish = CountDownLatch(1)
        answer = {
            it.responseHeaders["Content-Type"] = "text/event-stream"
            it.sendResponseHeaders(200, 0)
            it.responseBody.write("data: 1\n\n".toByteArray())
            it.responseBody.flush()
            finish.await(10, TimeUnit.SECONDS)
            it.close()
        }
        val response = browser.send(request("$UI/events", "Cookie" to UI_COOKIE).build(), BodyHandlers.ofInputStream())
        assertEquals("data: 1", response.body().bufferedReader().use { it.readLine() })
        assertEquals(1, finish.count)
        finish.countDown()
    }

    @Test
    fun `interrupted response does not look complete`() {
        ServerSocket(0).use { dyingBot ->
            botPorts["one"] = dyingBot.localPort
            Thread.startVirtualThread {
                dyingBot.accept().use {
                    val headers = "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nTransfer-Encoding: chunked\r\n\r\n"
                    it.getOutputStream().write("${headers}5\r\nhello\r\n".toByteArray())
                }
            }
            assertFailsWith<IOException> { getUi("/") }
        }
    }

    @Test
    fun `connection stays usable after a HEAD request`() {
        answer = { it.answer("", "Content-Type" to "text/html") }
        val head = request("$UI/", "Cookie" to UI_COOKIE).HEAD().build()
        assertEquals(200, browser.send(head, BodyHandlers.discarding()).statusCode())
        assertEquals("HEAD", received.single().method)
        assertEquals(200, getUi("/").statusCode())
    }

    @Test
    fun `form body is not consumed by the panel`() {
        val form = "user=a%26b&password=c"
        val request = request(
            "$UI/login?x=1",
            "Cookie" to UI_COOKIE,
            "Content-Type" to "application/x-www-form-urlencoded",
        )
        browser.send(request.POST(BodyPublishers.ofString(form)).build(), BodyHandlers.discarding())
        with(received.single()) {
            assertEquals(form, String(body))
            assertEquals("${form.length}", header("Content-length"))
        }
    }

    @Test
    fun `body of unknown length is streamed`() {
        val upload = Random(1).nextBytes(20_000_000)
        val request = request("$UI/upload", "Cookie" to UI_COOKIE)
            .method("PATCH", BodyPublishers.ofInputStream { upload.inputStream() })
        assertEquals(200, browser.send(request.build(), BodyHandlers.discarding()).statusCode())
        with(received.single()) {
            assertEquals("PATCH", method)
            assertContentEquals(upload, body)
            assertEquals("chunked", header("Transfer-encoding"))
        }
    }

    @Test
    fun `stopped bot is a bad gateway`() {
        botPorts["one"] = ServerSocket(0).use { it.localPort }
        val response = getUi("/")
        assertEquals(502, response.statusCode())
        assertEquals("application/problem+json", response.header("Content-Type"))
        assertFalse("127.0.0.1" in response.text())

        val page = getUi("/", "Accept" to "text/html,*/*")
        assertEquals(502, page.statusCode())
        assertEquals("2", page.header("Refresh"))
        assertTrue("Waiting for the bot" in page.text())
    }

    private fun startBot(): HttpServer =
        HttpServer.create(InetSocketAddress(InetAddress.ofLiteral("127.0.0.1"), 0), 0).apply {
            executor = Executors.newVirtualThreadPerTaskExecutor()
            createContext("/") { exchange ->
                received += Received(exchange)
                answer(exchange)
            }
            start()
        }

    private fun HttpExchange.answer(body: String, vararg headers: Pair<String, String>, status: Int = 200) =
        answer(body.toByteArray(), *headers, status = status)

    private fun HttpExchange.answer(body: ByteArray, vararg headers: Pair<String, String>, status: Int = 200) = use {
        headers.forEach { (name, value) -> responseHeaders.add(name, value) }
        sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
        responseBody.write(body)
    }

    private fun gzip(text: String) = ByteArrayOutputStream().also { bytes ->
        GZIPOutputStream(bytes).use { it.write(text.toByteArray()) }
    }.toByteArray()

    private fun request(path: String, vararg headers: Pair<String, String>) =
        HttpRequest.newBuilder(URI("http://$panelHost$path")).apply { headers.forEach { header(it.first, it.second) } }

    private fun get(path: String, vararg headers: Pair<String, String>) =
        browser.send(request(path, *headers).build(), BodyHandlers.ofByteArray())

    private fun getUi(path: String, vararg headers: Pair<String, String>) = get(
        UI + path,
        "Cookie" to UI_COOKIE,
        *headers,
    )

    private fun post(path: String, vararg headers: Pair<String, String>) =
        browser.send(request(path, *headers).POST(BodyPublishers.noBody()).build(), BodyHandlers.ofByteArray())

    /** HTTP clients would normalize the path. */
    private fun sendRaw(path: String): String = Socket("localhost", panelPort).use { socket ->
        val request = "GET $path HTTP/1.1\r\nHost: $panelHost\r\nCookie: $UI_COOKIE\r\nConnection: close\r\n\r\n"
        socket.getOutputStream().write(request.toByteArray())
        socket.getInputStream().readAllBytes().decodeToString()
    }

    private fun HttpResponse<ByteArray>.text() = body().decodeToString()

    private fun HttpResponse<*>.header(name: String): String? = headers().firstValue(name).orElse(null)
}
