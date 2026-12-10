package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 插件配置是按路径改写的自由结构，这里锁住「深路径写入不丢兄弟键」。 */
class JsonTreeTest {

    private val root = Json.parseToJsonElement(
        """{"outer":{"inner":{"flag":true,"name":"a"},"keep":1},"other":"x"}""",
    ).jsonObject

    @Test
    fun `get walks nested objects and misses return null`() {
        assertEquals("a", JsonTree.stringOf(JsonTree.get(root, listOf("outer", "inner", "name"))))
        assertNull(JsonTree.get(root, listOf("outer", "missing")))
        assertNull(JsonTree.get(root, listOf("outer", "keep", "deeper")))
        assertEquals(root, JsonTree.get(root, emptyList()))
    }

    @Test
    fun `set replaces a leaf without dropping sibling keys`() {
        val updated = JsonTree.set(root, listOf("outer", "inner", "name"), JsonPrimitive("b"))

        assertEquals("b", JsonTree.stringOf(JsonTree.get(updated, listOf("outer", "inner", "name"))))
        assertEquals("true", JsonTree.get(updated, listOf("outer", "inner", "flag")).toString())
        assertEquals("1", JsonTree.get(updated, listOf("outer", "keep")).toString())
        // 原始对象不变
        assertEquals("a", JsonTree.stringOf(JsonTree.get(root, listOf("outer", "inner", "name"))))
    }

    @Test
    fun `set creates missing object path`() {
        val updated = JsonTree.set(buildJsonObject { put("a", 1) }, listOf("b", "c"), JsonPrimitive(2))
        assertEquals("2", JsonTree.get(updated, listOf("b", "c")).toString())
        assertEquals("1", updated["a"].toString())
    }

    @Test
    fun `helpers treat missing and null elements as empty`() {
        assertTrue(JsonTree.isNull(null))
        assertTrue(JsonTree.isNull(kotlinx.serialization.json.JsonNull))
        assertEquals("", JsonTree.stringOf(null))
        assertEquals(0.0, JsonTree.numberOf(null) ?: 0.0, 0.0)
        assertTrue(JsonTree.stringsOf(null).isEmpty())
        assertEquals(listOf("x"), JsonTree.stringsOf(JsonPrimitive("x")))
    }
}
