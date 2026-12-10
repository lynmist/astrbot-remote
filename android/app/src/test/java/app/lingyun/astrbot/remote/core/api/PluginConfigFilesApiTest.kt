package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import app.lingyun.astrbot.remote.core.net.FileUploader
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 插件 `file` 字段：列表、删除（DELETE 带 body）、上传（multipart + query）。 */
class PluginConfigFilesApiTest {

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

    private fun api() = AstrApi(
        AstrClient(
            baseUrl = AstrBaseUrl.parse(server.url("/").toString()),
            credential = AstrCredential.ApiKey("abk_test"),
        ),
    )

    private fun json(body: String) = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    @Test
    fun `listing files parses the files array`() {
        server.enqueue(json("""{"status":"ok","data":{"files":["files/reference/a.pdf","files/reference/b.txt"]}}"""))

        val files = runBlocking { api().pluginConfigFiles("astrbot_plugin_demo", "reference_files") }

        assertEquals(listOf("files/reference/a.pdf", "files/reference/b.txt"), files)
        assertEquals(
            "/api/v1/plugins/config-files?plugin_id=astrbot_plugin_demo&config_key=reference_files",
            server.takeRequest().path.orEmpty(),
        )
    }

    @Test
    fun `deleting a file sends a DELETE with a json body`() {
        server.enqueue(json("""{"status":"ok","message":"Deleted","data":{}}"""))

        runBlocking {
            api().deletePluginConfigFile("astrbot_plugin_demo", "reference_files", "files/reference/a.pdf")
        }

        val recorded = server.takeRequest()
        assertEquals("DELETE", recorded.method)
        assertEquals(
            "/api/v1/plugins/config-files?plugin_id=astrbot_plugin_demo&config_key=reference_files",
            recorded.path,
        )
        assertTrue(recorded.body.readUtf8().contains("\"path\":\"files/reference/a.pdf\""))
    }

    @Test
    fun `upload posts multipart with plugin and key query`() {
        server.enqueue(
            json("""{"status":"ok","data":{"uploaded":["files/reference/a.pdf"],"errors":[]}}"""),
        )

        val uploaded = runBlocking {
            FileUploader(OkHttpClient()).uploadPluginConfigFile(
                baseUrl = AstrBaseUrl.parse(server.url("/").toString()),
                headers = mapOf("X-API-Key" to "abk_test"),
                pluginId = "astrbot_plugin_demo",
                configKey = "reference_files",
                bytes = "hello".toByteArray(),
                filename = "a.pdf",
            )
        }

        assertEquals(listOf("files/reference/a.pdf"), uploaded)
        val recorded = server.takeRequest()
        assertEquals(
            "/api/v1/plugins/config-files?plugin_id=astrbot_plugin_demo&config_key=reference_files",
            recorded.path,
        )
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("name=\"file\""))
        assertTrue(body.contains("filename=\"a.pdf\""))
        assertTrue(body.contains("hello"))
    }
}
