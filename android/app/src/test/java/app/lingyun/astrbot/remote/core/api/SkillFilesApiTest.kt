package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** `/skills/files` 与 `/skills/file` 的契约：目录项、可编辑标记、写回 body。 */
class SkillFilesApiTest {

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
    fun `listing encodes skill name and parses directory entries`() {
        server.enqueue(
            json(
                """
                {"status":"ok","data":{"name":"my skill","path":"scripts","entries":[
                  {"name":"SKILL.md","path":"SKILL.md","type":"file","size":120,"editable":true},
                  {"name":"scripts","path":"scripts","type":"directory","size":0,"editable":false}
                ]}}
                """.trimIndent(),
            ),
        )

        val payload = runBlocking { api().skillFiles("my skill", "scripts") }

        assertEquals(2, payload.entries.size)
        assertTrue(payload.entries[0].editable)
        assertTrue(payload.entries[1].isDirectory)
        val path = server.takeRequest().path.orEmpty()
        assertEquals("/api/v1/skills/files?skill_name=my%20skill&path=scripts", path)
    }

    @Test
    fun `file payload keeps read-only flag and content`() {
        server.enqueue(
            json(
                """{"status":"ok","data":{"name":"s","path":"SKILL.md","content":"# hi","size":4,"editable":false}}""",
            ),
        )

        val file = runBlocking { api().skillFile("s", "SKILL.md") }

        assertEquals("# hi", file.content)
        assertFalse(file.editable)
        assertEquals(
            "/api/v1/skills/file?skill_name=s&path=SKILL.md",
            server.takeRequest().path.orEmpty(),
        )
    }

    @Test
    fun `saving a file sends skill_name path and content`() {
        server.enqueue(json("""{"status":"ok","data":{"name":"s","path":"SKILL.md","size":6}}"""))

        runBlocking { api().saveSkillFile("s", "SKILL.md", "# new") }

        val recorded = server.takeRequest()
        assertEquals("PUT", recorded.method)
        assertEquals("/api/v1/skills/file", recorded.path)
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"skill_name\":\"s\""))
        assertTrue(body.contains("\"path\":\"SKILL.md\""))
        assertTrue(body.contains("\"content\":\"# new\""))
    }
}
