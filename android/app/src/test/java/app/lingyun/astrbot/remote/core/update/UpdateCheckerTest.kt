package app.lingyun.astrbot.remote.core.update

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpdateCheckerTest {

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

    private fun checker() = UpdateChecker(
        http = OkHttpClient(),
        userAgent = "AstrBotRemote/test",
        releaseApi = server.url("/releases/latest").toString(),
    )

    @Test
    fun `parses tag and publication date`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"tag_name":"v1.4.2","published_at":"2026-12-01T08:30:00Z"}"""),
        )

        val release = runBlocking { checker().latest() }

        assertEquals("1.4.2", release?.version)
        assertEquals("2026-12-01", release?.publishedAt)
        assertEquals("AstrBotRemote/test", server.takeRequest().getHeader("User-Agent"))
    }

    @Test
    fun `404 means no release yet`() {
        server.enqueue(MockResponse().setResponseCode(404).setBody("{}"))

        val release = runBlocking { checker().latest() }

        assertEquals("", release?.version)
    }

    @Test
    fun `network failure and bad json return null`() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))
        assertNull(runBlocking { checker().latest() })

        server.enqueue(
            MockResponse().setResponseCode(200).setBody("not-json"),
        )
        assertNull(runBlocking { checker().latest() })
    }

    @Test
    fun `isNewer compares numeric segments`() {
        assertTrue(UpdateChecker.isNewer("1.4.2", "1.4.1"))
        assertTrue(UpdateChecker.isNewer("2", "1.9.9"))
        assertFalse(UpdateChecker.isNewer("1.4.1", "1.4.1"))
        assertFalse(UpdateChecker.isNewer("1.4", "1.4.1"))
    }
}
