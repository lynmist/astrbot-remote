package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AstrClientTest {

    @Serializable
    private data class Ping(val ok: Boolean = false, val note: String? = null)

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun client(
        credential: AstrCredential = AstrCredential.ApiKey("abk_test"),
        url: String = server.url("/").toString(),
    ) = AstrClient(
        baseUrl = AstrBaseUrl.parse(url),
        credential = credential,
        http = AstrClient.defaultHttpClient().newBuilder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.SECONDS)
            .build(),
    )

    private fun ok(body: String = """{"status":"ok","message":"","data":{"ok":true}}""") =
        MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody(body)

    @Test
    fun `api key is sent as x-api-key and data is unwrapped`() {
        server.enqueue(ok())

        val result = runBlocking { client().get("api/v1/ping", Ping.serializer()) }

        assertEquals(true, result.ok)
        val recorded = server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals("/api/v1/ping", recorded.path)
        assertEquals("abk_test", recorded.getHeader("X-API-Key"))
        assertNull(recorded.getHeader("Authorization"))
        assertNull(recorded.getHeader("Cookie"))
    }

    @Test
    fun `session credential is sent as dashboard jwt cookie`() {
        server.enqueue(ok())

        runBlocking {
            client(AstrCredential.Session("jwt-value")).get("api/v1/ping", Ping.serializer())
        }

        val recorded = server.takeRequest()
        assertEquals("astrbot_dashboard_jwt=jwt-value", recorded.getHeader("Cookie"))
        assertNull(recorded.getHeader("Authorization"))
    }

    @Test
    fun `reverse proxy sub path is preserved`() {
        server.enqueue(ok())

        runBlocking {
            client(url = server.url("/astrbot/").toString()).get("api/v1/ping", Ping.serializer())
        }

        assertEquals("/astrbot/api/v1/ping", server.takeRequest().path)
    }

    @Test
    fun `401 becomes unauthorized and keeps server message`() {
        server.enqueue(
            MockResponse().setResponseCode(401)
                .setBody("""{"status":"error","message":"API key 无效"}"""),
        )

        val error = assertThrows(AstrException.Unauthorized::class.java) {
            runBlocking { client().get("api/v1/ping", Ping.serializer()) }
        }
        assertEquals("API key 无效", error.message)
    }

    @Test
    fun `403 becomes forbidden and remembers the requested scope`() {
        server.enqueue(
            MockResponse().setResponseCode(403)
                .setBody("""{"status":"error","message":"Insufficient API key scope"}"""),
        )

        val error = assertThrows(AstrException.Forbidden::class.java) {
            runBlocking { client().get("api/v1/stats", Ping.serializer(), scope = "system") }
        }
        assertEquals("system", error.scope)
        assertEquals("Insufficient API key scope", error.message)
    }

    @Test
    fun `500 becomes http failure with the code`() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))

        val error = assertThrows(AstrException.HttpFailure::class.java) {
            runBlocking { client().get("api/v1/ping", Ping.serializer()) }
        }
        assertEquals(500, error.code)
    }

    @Test
    fun `200 with status error becomes api error`() {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"status":"error","message":"插件未安装"}"""),
        )

        val error = assertThrows(AstrException.ApiError::class.java) {
            runBlocking { client().get("api/v1/ping", Ping.serializer()) }
        }
        assertEquals("插件未安装", error.message)
    }

    @Test
    fun `html error page becomes decode error`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>not json</html>"))

        assertThrows(AstrException.Decode::class.java) {
            runBlocking { client().get("api/v1/ping", Ping.serializer()) }
        }
    }

    @Test
    fun `missing data becomes decode error`() {
        server.enqueue(ok("""{"status":"ok","message":"ok"}"""))

        assertThrows(AstrException.Decode::class.java) {
            runBlocking { client().get("api/v1/ping", Ping.serializer()) }
        }
    }

    @Test
    fun `refused connection becomes network error`() {        val offline = AstrClient(
            baseUrl = AstrBaseUrl.parse("http://127.0.0.1:1/"),
            credential = AstrCredential.ApiKey("abk_test"),
            http = AstrClient.defaultHttpClient().newBuilder()
                .connectTimeout(1, TimeUnit.SECONDS)
                .callTimeout(2, TimeUnit.SECONDS)
                .build(),
        )

        assertThrows(AstrException.Network::class.java) {
            runBlocking { offline.get("api/v1/ping", Ping.serializer()) }
        }
    }

    @Test
    fun `cancelling the coroutine aborts the in flight call`() {
        val arrived = CompletableDeferred<Unit>()
        val cancelObserved = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                arrived.complete(Unit)
                release.await(5, TimeUnit.SECONDS)
                return ok()
            }
        }
        val listener = object : EventListener() {
            override fun canceled(call: Call, ioe: IOException) {
                cancelObserved.complete(Unit)
            }

            override fun callFailed(call: Call, ioe: IOException) {
                if (ioe.message?.contains("Canceled") == true) cancelObserved.complete(Unit)
            }
        }
        val http = AstrClient.defaultHttpClient().newBuilder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.SECONDS)
            .eventListener(listener)
            .build()
        val client = AstrClient(
            baseUrl = AstrBaseUrl.parse(server.url("/").toString()),
            credential = AstrCredential.ApiKey("abk_test"),
            http = http,
        )

        try {
            runBlocking {
                val job = launch { client.get("api/v1/ping", Ping.serializer()) }
                arrived.await()
                job.cancel()
                // 回调式 enqueue：协程要立刻结束，OkHttp 那边的请求也要真的被 cancel。
                withTimeout(2_000) { job.join() }
                withTimeout(2_000) { cancelObserved.await() }
                assertTrue(job.isCancelled)
            }
        } finally {
            release.countDown()
        }
    }
}
