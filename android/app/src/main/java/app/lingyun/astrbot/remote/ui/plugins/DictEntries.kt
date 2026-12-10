package app.lingyun.astrbot.remote.ui.plugins

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 键值对编辑器的一行。 */
data class DictEntry(val key: String, val value: String)

/**
 * `dict` 字段的纯数据转换，放在 UI 层外面方便单测：
 * - 未改动的值保留原 JSON 类型（数字/布尔不会被改成字符串）；
 * - 新增或改过的值默认写字符串，只有原本就是数字/布尔的键才按字面量解析。
 */
object DictEntries {

    fun from(json: JsonObject): List<DictEntry> =
        json.entries.map { (key, element) -> DictEntry(key, render(element)) }

    fun toJson(entries: List<DictEntry>, original: JsonObject): JsonObject {
        val result = LinkedHashMap<String, JsonElement>()
        entries.forEach { entry ->
            val key = entry.key.trim()
            if (key.isEmpty()) return@forEach
            val originalValue = original[key]
            result[key] = when {
                originalValue != null && render(originalValue) == entry.value -> originalValue
                originalValue is JsonPrimitive && !originalValue.isString ->
                    parseLiteral(entry.value) ?: JsonPrimitive(entry.value)
                else -> JsonPrimitive(entry.value)
            }
        }
        return JsonObject(result)
    }

    private fun render(element: JsonElement): String =
        if (element is JsonPrimitive) element.content else element.toString()

    private fun parseLiteral(text: String): JsonElement? {
        val trimmed = text.trim()
        if (trimmed == "true" || trimmed == "false") return JsonPrimitive(trimmed.toBoolean())
        trimmed.toLongOrNull()?.let { return JsonPrimitive(it) }
        trimmed.toDoubleOrNull()?.let { return JsonPrimitive(it) }
        return null
    }
}
