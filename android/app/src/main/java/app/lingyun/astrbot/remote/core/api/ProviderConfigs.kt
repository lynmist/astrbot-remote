package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 模型条目（provider）的配置拼装。放在 core 里是为了能单测：
 * 服务端只校验 `id` / `provider_source_id` / `model`，其余字段必须原样保留。
 * 字段与桌面端 `buildModelProviderConfig()` 对齐，不把来源的 key / api_base 抄进条目。
 */
object ProviderConfigs {

    /** 模型条目 id 形如 `来源id/模型名`；来源 id 本身可能带 `/`，所以只拼一次。 */
    fun providerId(sourceId: String, model: String): String = "$sourceId/$model"

    fun forNewModel(sourceId: String, model: String, enabled: Boolean): JsonObject = buildJsonObject {
        put("id", JsonPrimitive(providerId(sourceId, model)))
        put("enable", JsonPrimitive(enabled))
        put("provider_source_id", JsonPrimitive(sourceId))
        put("model", JsonPrimitive(model))
        put("modalities", buildJsonArray { add(JsonPrimitive("text")) })
        put("custom_extra_body", JsonObject(emptyMap()))
    }

    /** 编辑：保留原条目全部字段，只覆盖 id / model / enable。 */
    fun withModel(base: JsonObject, sourceId: String, model: String, enabled: Boolean): JsonObject =
        buildJsonObject {
            base.forEach { (key, value) -> put(key, value) }
            put("id", JsonPrimitive(providerId(sourceId, model)))
            put("model", JsonPrimitive(model))
            put("enable", JsonPrimitive(enabled))
            if (base["provider_source_id"] == null) put("provider_source_id", JsonPrimitive(sourceId))
        }

    /** 从条目原始配置里取模型名，取不到时退回展示值。 */
    fun modelOf(config: JsonObject, fallback: String?): String =
        (config["model"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: fallback.orEmpty()
}
