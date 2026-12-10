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

/** `GET /plugins/config-files?plugin_id=&config_key=` → `{files:[相对路径]}`。 */
@Serializable
data class PluginConfigFilesPayload(
    val files: List<String> = emptyList(),
)

/** `GET /plugins/{id}/readme` 与 `/changelog` 都是 `{content: string|null}`，没有返回时就报错。 */
@Serializable
data class PluginDocPayload(
    val content: String? = null,
)
