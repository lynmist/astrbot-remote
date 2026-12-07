package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 在任意深度的 JsonObject 里按路径读写；插件配置是自由结构，只能这么走。 */
object JsonTree {

    fun get(root: JsonObject, path: List<String>): JsonElement? {
        var current: JsonElement = root
        for (key in path) {
            val obj = current as? JsonObject ?: return null
            current = obj[key] ?: return null
        }
        return current
    }

    fun set(root: JsonObject, path: List<String>, value: JsonElement): JsonObject {
        if (path.isEmpty()) return value as? JsonObject ?: root
        val head = path.first()
        val rest = path.drop(1)
        val child = root[head] as? JsonObject ?: JsonObject(emptyMap())
        val updated = set(child, rest, value)
        return JsonObject(root.toMutableMap().apply { put(head, updated) })
    }

    fun stringOf(element: JsonElement?): String = when (element) {
        is JsonPrimitive -> element.content
        else -> ""
    }

    fun booleanOf(element: JsonElement?): Boolean =
        (element as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false

    fun numberOf(element: JsonElement?): Double? =
        if (element is JsonPrimitive && !element.isString) element.content.toDoubleOrNull() else null

    fun stringsOf(element: JsonElement?): List<String> = when (element) {
        is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        is JsonPrimitive -> listOf(element.content).filter { it.isNotBlank() }
        else -> emptyList()
    }

    fun isNull(element: JsonElement?): Boolean = element == null || element is JsonNull
}
