package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Neo 技能接口：`data` 两种形状、候选/发布字段映射、promote 请求体。 */
class NeoSkillApiTest {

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
    fun `candidates accept a bare array and map candidate fields`() {
        val raw = Json.parseToJsonElement(
            """
            {"status":"ok","data":[
              {"id":"cand_1","skill_key":"demo.skill","status":"pending","latest_score":0.8,"payload_ref":"p1"},
              {"id":"cand_2","skill_key":"demo.two","status":"passed"}
            ]}
            """.trimIndent(),
        )

        val items = NeoSkillParser.parse(raw)

        assertEquals(2, items.size)
        assertEquals("cand_1", items[0].id)
        assertEquals("demo.skill", items[0].skillKey)
        assertEquals("pending", items[0].status)
        assertEquals("0.8", items[0].score)
        assertEquals("cand_2", items[1].id)
    }

    @Test
    fun `releases accept an items wrapper and map stage and active`() {
        val raw = Json.parseToJsonElement(
            """
            {"status":"ok","data":{"items":[
              {"id":"rel_1","skill_key":"demo.skill","stage":"stable","version":"3","is_active":true}
            ]}}
            """.trimIndent(),
        )

        val items = NeoSkillParser.parse(raw)

        assertEquals(1, items.size)
        assertEquals("stable", items[0].status)
        assertEquals("3", items[0].version)
        assertTrue(items[0].active)
        assertNull(items[0].score)
    }

    @Test
    fun `missing ids and unknown payloads are ignored`() {
        assertTrue(NeoSkillParser.parse(Json.parseToJsonElement("""{"status":"ok","data":[]}""")).isEmpty())
        assertTrue(NeoSkillParser.parse(Json.parseToJsonElement("""{"status":"ok","data":{"items":[{},{}]}}""")).isEmpty())
        assertTrue(NeoSkillParser.parse(Json.parseToJsonElement("""{"status":"error","message":"no neo"}""")).isEmpty())
    }

    @Test
    fun `candidate query encodes filters`() {
        server.enqueue(json("""{"status":"ok","data":[]}"""))

        runBlocking { api().neoCandidates(skillKey = "demo skill", status = "pending") }

        assertEquals(
            "/api/v1/skills/neo/candidates?limit=100&skill_key=demo%20skill&status=pending",
            server.takeRequest().path.orEmpty(),
        )
    }

    @Test
    fun `promote sends candidate stage and sync flag`() {
        server.enqueue(json("""{"status":"ok","data":{}}"""))

        runBlocking { api().promoteNeoCandidate("cand_1", "stable") }

        val recorded = server.takeRequest()
        assertEquals("/api/v1/skills/neo/promote", recorded.path)
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"candidate_id\":\"cand_1\""))
        assertTrue(body.contains("\"stage\":\"stable\""))
        assertTrue(body.contains("\"sync_to_local\":true"))
    }

    @Test
    fun `rollback sends release id`() {
        server.enqueue(json("""{"status":"ok","data":{}}"""))

        runBlocking { api().rollbackNeoRelease("rel_1") }

        val recorded = server.takeRequest()
        assertEquals("/api/v1/skills/neo/rollback", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("\"release_id\":\"rel_1\""))
    }

    @Test
    fun `deleting a candidate and a release uses their own endpoints`() {
        server.enqueue(json("""{"status":"ok","data":{}}"""))
        server.enqueue(json("""{"status":"ok","data":{}}"""))

        runBlocking {
            api().deleteNeoCandidate("cand_1")
            api().deleteNeoRelease("rel_1")
        }

        val candidate = server.takeRequest()
        assertEquals("/api/v1/skills/neo/candidates/delete", candidate.path)
        assertTrue(candidate.body.readUtf8().contains("\"candidate_id\":\"cand_1\""))

        val release = server.takeRequest()
        assertEquals("/api/v1/skills/neo/releases/delete", release.path)
        assertTrue(release.body.readUtf8().contains("\"release_id\":\"rel_1\""))
    }
}
