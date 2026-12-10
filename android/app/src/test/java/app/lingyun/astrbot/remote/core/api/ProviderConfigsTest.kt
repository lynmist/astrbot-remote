package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 模型条目的 id / model / enable 是服务端唯一强校验的三项，拼错会直接 400。 */
class ProviderConfigsTest {

    @Test
    fun `new model keeps id source-model and never copies source secrets`() {
        val config = ProviderConfigs.forNewModel("openai-main", "gpt-4o", enabled = true)

        assertEquals("openai-main/gpt-4o", config.str("id"))
        assertEquals("openai-main", config.str("provider_source_id"))
        assertEquals("gpt-4o", config.str("model"))
        assertTrue(config.bool("enable"))
        assertNull("来源的 key 不能抄进条目", config["key"])
        assertNull("来源的 api_base 不能抄进条目", config["api_base"])
        assertTrue(config["modalities"].toString().contains("text"))
    }

    @Test
    fun `edit keeps unknown fields and rewrites only id model enable`() {
        val base = buildJsonObject {
            put("id", "src/old")
            put("enable", false)
            put("timeout", 30)
            put("custom_extra_body", JsonObject(emptyMap()))
        }

        val merged = ProviderConfigs.withModel(base, "src", "new", enabled = true)

        assertEquals("src/new", merged.str("id"))
        assertEquals("new", merged.str("model"))
        assertTrue(merged.bool("enable"))
        assertEquals("30", merged["timeout"].toString())
        assertEquals("{}", merged["custom_extra_body"].toString())
        // 原始对象不能被就地修改
        assertEquals("src/old", base.str("id"))
        assertFalse(base.bool("enable"))
    }

    @Test
    fun `edit adds provider_source_id when the record predates sources`() {
        val merged = ProviderConfigs.withModel(buildJsonObject { put("id", "legacy") }, "src", "m", false)
        assertEquals("src", merged.str("provider_source_id"))
        assertEquals("src/m", merged.str("id"))
        assertFalse(merged.bool("enable"))
    }

    @Test
    fun `modelOf prefers config over the display fallback`() {
        assertEquals("gpt-4o", ProviderConfigs.modelOf(buildJsonObject { put("model", "gpt-4o") }, "x"))
        assertEquals("fallback", ProviderConfigs.modelOf(JsonObject(emptyMap()), "fallback"))
        assertEquals("", ProviderConfigs.modelOf(JsonObject(emptyMap()), null))
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()

    private fun JsonObject.bool(key: String): Boolean =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false
}
