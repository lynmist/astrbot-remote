package app.lingyun.astrbot.remote.ui.plugins

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** `_conf_schema.json` 的 template_list / dict / file 解析。 */
class FieldSpecsTest {

    private fun specs(text: String) = FieldSpecs.parse(Json.parseToJsonElement(text).jsonObject)

    @Test
    fun `template list parses templates and display item`() {
        val spec = specs(
            """
            {
              "rules": {
                "type": "template_list",
                "description": "自动回复规则",
                "default": [],
                "templates": {
                  "keyword": {
                    "name": "关键词回复",
                    "display_item": "keyword",
                    "items": {
                      "keyword": {"type": "string", "description": "关键词", "default": "help"},
                      "reply": {"type": "text", "description": "回复内容", "default": "请描述你遇到的问题。"}
                    }
                  }
                }
              }
            }
            """.trimIndent(),
        ).single()

        assertEquals(1, spec.templates.size)
        val template = spec.templates.single()
        assertEquals("keyword", template.key)
        assertEquals("关键词回复", template.name)
        assertEquals("keyword", template.displayItem)
        assertEquals(listOf("keyword", "reply"), template.fields.map { it.key })
        assertEquals("help", template.fields.first().defaultValue.toString().trim('"'))
    }

    @Test
    fun `dict and file keep their defaults`() {
        val parsed = specs(
            """
            {
              "headers": {"type": "dict", "description": "请求头", "default": {"X-App": "demo"}},
              "files": {"type": "file", "description": "参考文件", "default": [], "file_types": ["pdf","txt"]}
            }
            """.trimIndent(),
        ).associateBy { it.key }

        assertNotNull(parsed["headers"]?.defaultValue)
        assertEquals("""{"X-App":"demo"}""", parsed["headers"]?.defaultValue.toString())
        assertEquals("[]", parsed["files"]?.defaultValue.toString())
    }

    @Test
    fun `template list without templates still parses the field`() {
        val spec = specs(
            """{"rules":{"type":"template_list","description":"规则"}}""",
        ).single()

        assertTrue(spec.templates.isEmpty())
        assertEquals("template_list", spec.type)
    }
}
