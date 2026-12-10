package app.lingyun.astrbot.remote.ui.plugins

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** dict 编辑器的纯转换：未改动值保留类型，新增值默认字符串。 */
class DictEntriesTest {

    private fun obj(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `from renders every value as text`() {
        val entries = DictEntries.from(obj("""{"a":"x","n":3,"b":true}"""))
        assertEquals(listOf(DictEntry("a", "x"), DictEntry("n", "3"), DictEntry("b", "true")), entries)
    }

    @Test
    fun `unchanged values keep their original json type`() {
        val original = obj("""{"n":3,"b":true,"s":"3"}""")
        val updated = DictEntries.toJson(
            listOf(DictEntry("n", "3"), DictEntry("b", "true"), DictEntry("s", "3")),
            original,
        )

        assertEquals("3", updated["n"].toString()) // 数字仍是数字
        assertTrue(updated["b"].toString() == "true")
        assertEquals("\"3\"", updated["s"].toString()) // 字符串仍是字符串
        assertEquals(3, (updated["n"] as kotlinx.serialization.json.JsonPrimitive).content.toInt())
    }

    @Test
    fun `editing a number keeps the number type`() {
        val original = obj("""{"n":3}""")
        val updated = DictEntries.toJson(listOf(DictEntry("n", "42")), original)
        assertEquals("42", updated["n"].toString())
    }

    @Test
    fun `new values default to strings so leading zeros survive`() {
        val updated = DictEntries.toJson(
            listOf(DictEntry("phone", "00123"), DictEntry("flag", "true")),
            JsonObject(emptyMap()),
        )
        assertEquals("\"00123\"", updated["phone"].toString())
        assertEquals("\"true\"", updated["flag"].toString())
    }

    @Test
    fun `blank keys are dropped and later duplicates win`() {
        val updated = DictEntries.toJson(
            listOf(
                DictEntry("", "ignored"),
                DictEntry("  ", "ignored"),
                DictEntry("k", "one"),
                DictEntry("k", "two"),
            ),
            JsonObject(emptyMap()),
        )
        assertEquals(1, updated.size)
        assertEquals("\"two\"", updated["k"].toString())
    }

    @Test
    fun `non primitive values round trip as compact json text`() {
        val original = buildJsonObject { put("nested", buildJsonObject { put("a", 1) }) }
        val entries = DictEntries.from(original)
        assertEquals("""{"a":1}""", entries.single().value)
        val updated = DictEntries.toJson(entries, original)
        assertEquals("""{"a":1}""", updated["nested"].toString())
    }
}
