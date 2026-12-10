package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 市场规范（AstrBot docs/zh/dev/plugin-market）里的 i18n 选择顺序：zh-CN → zh → 默认。 */
class MarketParserTest {

    private fun parse(text: String) = MarketParser.parse(Json.parseToJsonElement(text).jsonObject)

    @Test
    fun `category prefers simplified chinese then plain chinese then display name`() {
        val registry = parse(
            """
            {"${'$'}meta":{"schema_version":1,"categories":[
              {"id":"util","display_name":"Utilities","i18n":{
                "zh-CN":{"display_name":"实用工具"},"zh":{"display_name":"工具"},"en-US":{"display_name":"Utilities"}}},
              {"id":"ai","display_name":"AI","i18n":{"zh":{"display_name":"智能"}}},
              {"id":"misc","display_name":"Misc"}
            ]}}
            """.trimIndent(),
        )

        assertEquals("实用工具", registry.meta.categories[0].title)
        assertEquals("智能", registry.meta.categories[1].title)
        assertEquals("Misc", registry.meta.categories[2].title)
    }

    @Test
    fun `plugin display name and summary fall back through i18n`() {
        val registry = parse(
            """
            {"${'$'}meta":{"schema_version":1},
             "alice/hello":{"author":"alice","name":"hello","display_name":"Hello",
               "short_desc":"short","i18n":{"zh-CN":{"display_name":"你好","short_desc":"短说明"}}},
             "bob/plain":{"author":"bob","name":"plain","display_name":"Plain"}}
            """.trimIndent(),
        )

        val hello = registry.plugins.first { it.name == "hello" }
        assertEquals("你好", hello.title)
        assertEquals("短说明", hello.summary)
        assertEquals("Plain", registry.plugins.first { it.name == "plain" }.title)
    }

    @Test
    fun `missing meta and legacy author-less keys still parse`() {
        val registry = parse("""{"legacy_plugin":{"name":"legacy_plugin","version":"1.0.0"}}""")

        assertEquals(1, registry.plugins.size)
        assertEquals("legacy_plugin", registry.plugins[0].pluginId)
        assertEquals("legacy_plugin", registry.plugins[0].title)
    }
}
