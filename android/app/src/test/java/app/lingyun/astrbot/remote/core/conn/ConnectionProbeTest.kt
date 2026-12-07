package app.lingyun.astrbot.remote.core.conn

import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ConnectionProbeTest {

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

    private fun api(credential: AstrCredential = AstrCredential.ApiKey("abk_test")) = AstrApi(
        AstrClient(
            baseUrl = AstrBaseUrl.parse(server.url("/").toString()),
            credential = credential,
        ),
    )

    private fun json(body: String, code: Int = 200) = MockResponse()
        .setResponseCode(code)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    private fun enqueueStartTime() =
        server.enqueue(json("""{"status":"ok","message":null,"data":{"start_time":1765000000}}"""))

    private fun enqueueBots() = server.enqueue(
        json(
            """{"status":"ok","message":null,"data":{"platforms":[],"summary":{"total":0,"running":0,"error":0,"total_errors":0}}}""",
        ),
    )

    private fun enqueuePlugins() = server.enqueue(json("""{"status":"ok","message":null,"data":[]}"""))

    @Test
    fun `key with plugin and bot scopes can also read the version through a session`() {
        enqueueStartTime()
        enqueueBots()
        enqueuePlugins()
        server.enqueue(json("""{"status":"ok","message":null,"data":{"version":"4.30.3"}}"""))

        val result = runBlocking { ConnectionProbe.run(api(AstrCredential.Session("jwt"))) }

        assertTrue(result.reachable)
        assertTrue(result.authorized)
        assertNotNull(result.latencyMs)
        assertTrue(result.capability.bots)
        assertTrue(result.capability.plugins)
        assertTrue(result.capability.system)
        assertEquals("4.30.3", result.version)
    }

    @Test
    fun `api key alone leaves the system capability locked`() {
        enqueueStartTime()
        enqueueBots()
        enqueuePlugins()
        server.enqueue(
            json("""{"status":"error","message":"Insufficient API key scope"}""", code = 403),
        )

        val result = runBlocking { ConnectionProbe.run(api()) }

        assertTrue(result.reachable)
        assertTrue(result.authorized)
        assertTrue(result.capability.bots)
        assertTrue(result.capability.plugins)
        assertFalse(result.capability.system)
        assertNull(result.version)
    }

    @Test
    fun `revoked key is reachable but unauthorized`() {
        enqueueStartTime()
        server.enqueue(json("""{"status":"error","message":"Invalid API key"}""", code = 401))
        server.enqueue(json("""{"status":"error","message":"Invalid API key"}""", code = 401))
        server.enqueue(json("""{"status":"error","message":"Invalid API key"}""", code = 401))

        val result = runBlocking { ConnectionProbe.run(api()) }

        assertTrue(result.reachable)
        assertFalse(result.authorized)
        assertFalse(result.capability.bots)
        assertFalse(result.capability.plugins)
        assertFalse(result.capability.system)
    }

    @Test
    fun `dead host is reported as unreachable without touching the other endpoints`() {
        server.enqueue(json("boom", code = 500))

        val result = runBlocking { ConnectionProbe.run(api()) }

        assertFalse(result.reachable)
        assertFalse(result.authorized)
        assertNull(result.latencyMs)
        assertEquals(1, server.requestCount)
    }
}
