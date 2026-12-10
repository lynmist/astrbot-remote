package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 人格文件夹树与 sort_order：子文件夹只在 `/personas/tree` 里出现。 */
class PersonaDtosTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `folder tree parses nested children and keeps sort order`() {
        val raw = """
            [{"folder_id":"a","name":"A","parent_id":null,"sort_order":1,"children":[
               {"folder_id":"a1","name":"A1","parent_id":"a","sort_order":2,"children":[]}
            ]}]
        """.trimIndent()

        val roots = json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(PersonaFolder.serializer()),
            raw,
        )

        assertEquals(1, roots.size)
        assertEquals(1, roots[0].sortOrder)
        assertEquals("A1", roots[0].children.single().title)
        assertEquals("a", roots[0].children.single().parentId)
    }

    @Test
    fun `flat folder list still decodes because children default to empty`() {
        val raw = """[{"folder_id":"root","name":"Root","parent_id":null,"sort_order":0}]"""
        val folders = json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(PersonaFolder.serializer()),
            raw,
        )
        assertEquals(0, folders.single().children.size)
        assertNull(folders.single().parentId)
    }

    @Test
    fun `persona sort order is decoded and defaults when absent`() {
        val raw = """[{"persona_id":"p1","system_prompt":"hi","sort_order":7},{"persona_id":"p2","system_prompt":"yo"}]"""
        val personas = json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(Persona.serializer()),
            raw,
        )
        assertEquals(7, personas[0].sortOrder)
        assertEquals(0, personas[1].sortOrder)
    }

    @Test
    fun `order item serializes sort_order with snake case`() {
        val encoded = Json.encodeToString(
            PersonaSortItem.serializer(),
            PersonaSortItem(id = "p1", type = "persona", sortOrder = 3),
        )
        val obj = Json.parseToJsonElement(encoded).jsonObject
        assertEquals("3", obj["sort_order"].toString())
        assertEquals("persona", obj["type"].toString().trim('"'))
    }

    @Test
    fun `active umos payload resolves labels`() {
        val raw = """
            {"umos":["qq:GroupMessage:1"],"umo_infos":[{"umo":"qq:GroupMessage:1","auto_name":"群聊"}]}
        """.trimIndent()
        val payload = json.decodeFromString(ActiveUmosPayload.serializer(), raw)
        assertEquals("群聊", payload.labelOf("qq:GroupMessage:1"))
        assertEquals("unknown", payload.labelOf("unknown"))
    }

    @Test
    fun `senders payload title prefers sender_name`() {
        val raw = """{"senders":[{"sender_id":"42","sender_name":"小明","platform":"qq"}],"has_more":false}"""
        val payload = json.decodeFromString(SessionSendersPayload.serializer(), raw)
        assertEquals("小明", payload.senders.single().title)
        assertEquals("42", payload.senders.single().senderId)
    }

    @Test
    fun `empty array shapes stay empty rather than throwing`() {
        assertEquals(0, json.decodeFromString(ActiveUmosPayload.serializer(), "{}").umos.size)
        assertEquals(0, json.decodeFromString(SessionSendersPayload.serializer(), "{}").senders.size)
        assertEquals(0, Json.parseToJsonElement("[]").jsonArray.size)
    }
}
