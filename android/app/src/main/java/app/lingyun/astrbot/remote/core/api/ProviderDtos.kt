package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 提供商（provider）本身是“来源 + 模型”的组合，服务端会把来源字段合并进来，
 * id 形如 `deepseek-responses/deepseek-flash`；来源才是存 Base URL 和 Key 的地方。
 */
@Serializable
data class ProvidersPayload(
    val providers: List<ProviderSummary> = emptyList(),
)

@Serializable
data class ProviderSummary(
    val id: String = "",
    val model: String? = null,
    val type: String = "",
    @SerialName("provider_type") val providerType: String? = null,
    @SerialName("provider_source_id") val sourceId: String? = null,
    val provider: String? = null,
    val enable: Boolean = true,
    @SerialName("api_base") val apiBase: String? = null,
    /** 通常是字符串数组，语音类模板回的是单个字符串，所以保留原始 JSON。 */
    val key: JsonElement? = null,
) {
    val title: String get() = model?.takeIf { it.isNotBlank() } ?: id
    val maskedKey: String get() = maskSecret(key)
}

@Serializable
data class ProviderSourcesPayload(
    @SerialName("provider_sources") val sources: List<ProviderSource> = emptyList(),
)

@Serializable
data class ProviderSource(
    val id: String = "",
    val provider: String = "",
    val type: String = "",
    @SerialName("provider_type") val providerType: String? = null,
    @SerialName("api_base") val apiBase: String? = null,
    val key: JsonElement? = null,
    val enable: Boolean = true,
    /** 原始记录，编辑时整份回写，避免丢掉 custom_headers / proxy / timeout。 */
    val raw: JsonObject = JsonObject(emptyMap()),
) {
    val maskedKey: String get() = maskSecret(key)

    val plainKey: String
        get() = when (val element = key) {
            is JsonArray -> (element.firstOrNull() as? JsonPrimitive)?.content.orEmpty()
            is JsonPrimitive -> element.content
            else -> ""
        }
}

object ProviderSourceParser {

    fun parse(element: JsonElement): List<ProviderSource> {
        val array = when (element) {
            is JsonArray -> element
            is JsonObject -> element["provider_sources"] as? JsonArray ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        return array.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            ProviderSource(
                id = JsonTree.stringOf(obj["id"]),
                provider = JsonTree.stringOf(obj["provider"]),
                type = JsonTree.stringOf(obj["type"]),
                providerType = JsonTree.stringOf(obj["provider_type"]).takeIf { it.isNotBlank() },
                apiBase = JsonTree.stringOf(obj["api_base"]).takeIf { it.isNotBlank() },
                key = obj["key"],
                enable = (obj["enable"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: true,
                raw = obj,
            )
        }
    }
}

/** `GET /provider-sources/{id}/models`：models 是裸字符串数组，没有 id/name/启用状态。 */
@Serializable
data class SourceModelsPayload(
    val models: List<String> = emptyList(),
    @SerialName("provider_source_id") val sourceId: String = "",
)

@Serializable
data class ProviderTestResult(
    val id: String = "",
    val model: String? = null,
    val type: String? = null,
    val name: String? = null,
    val status: String = "",
    val error: String? = null,
) {
    val available: Boolean get() = status == "available"
}

@Serializable
data class ProviderIdRequest(
    @SerialName("provider_id") val providerId: String,
)

@Serializable
data class ProviderEnabledRequest(
    @SerialName("provider_id") val providerId: String,
    val enabled: Boolean,
)

private fun maskSecret(element: JsonElement?): String {
    val raw = when (element) {
        is JsonArray -> element.firstOrNull()?.let { (it as? JsonPrimitive)?.content }
        is JsonPrimitive -> element.content.takeIf { element.isString }
        else -> null
    }
    if (raw.isNullOrBlank()) return "未设置"
    return if (raw.length <= 8) "••••" else raw.take(4) + "…" + raw.takeLast(4)
}
