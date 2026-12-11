package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class SseClientTest {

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

    private fun client() = SseClient(
        OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build(),
    )

    @Test
    fun `heartbeat lines are skipped and only data payloads are emitted`() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(": ping\n\ndata: {\"type\":\"plain\"}\n\ndata: [DONE]\n\n"),
        )

        val events = client()
            .post(server.url("/api/v1/chat").toString(), "{}", emptyMap())
            .take(2)
            .toList()

        assertEquals(listOf("{\"type\":\"plain\"}", "[DONE]"), events)
    }

    @Test
    fun `403 becomes forbidden with the chat scope`() {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"status":"error"}"""))

        val error = assertThrows(AstrException.Forbidden::class.java) {
            runBlocking {
                client()
                    .get(server.url("/api/v1/chat/runs/r1/stream").toString(), emptyMap())
                    .toList()
            }
        }
        assertEquals("chat", error.scope)
    }

    @Test
    fun `401 becomes unauthorized instead of a generic http failure`() {
        server.enqueue(MockResponse().setResponseCode(401))

        assertThrows(AstrException.Unauthorized::class.java) {
            runBlocking {
                client()
                    .post(server.url("/api/v1/chat").toString(), "{}", emptyMap())
                    .toList()
            }
        }
    }
}
