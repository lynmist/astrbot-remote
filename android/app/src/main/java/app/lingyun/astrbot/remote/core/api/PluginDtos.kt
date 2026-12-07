package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * `GET /plugins/{id}/config`（与 `/config/schema` 是同一份数据）。
 * schema 在 `metadata[pluginName].items`；`metadata` 与 `config` 都可能为 null。
 */
@Serializable
data class PluginConfigPayload(
    @SerialName("plugin_name") val pluginName: String = "",
    @SerialName("log_level") val logLevel: String? = null,
    val metadata: JsonObject? = null,
    val config: JsonObject? = null,
) {
    fun schema(): JsonObject? =
        ((metadata?.get(pluginName) as? JsonObject)?.get("items")) as? JsonObject
}
