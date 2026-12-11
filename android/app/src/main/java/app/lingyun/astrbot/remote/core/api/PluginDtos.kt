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

/**
 * 插件视图。列表来自 metadata 的 `views`；入口配置接口（`/plugins/{id}/views/{name}`）
 * 额外给 `content_path`——带路径令牌的 HTML 地址，令牌与 Dashboard 会话同寿命，
 * 页面里的相对资源沿这个前缀自然继承令牌。
 */
@Serializable
data class PluginViewEntry(
    val name: String = "",
    val title: String = "",
    val description: String = "",
    /** 只有 `plugin_page` 是能在 App 里独立打开的页；其它 target 需要聊天宿主。 */
    val target: String = "plugin_page",
    @SerialName("i18n_key") val i18nKey: String? = null,
    @SerialName("content_path") val contentPath: String? = null,
    @SerialName("icon_url") val iconUrl: String? = null,
) {
    val displayTitle: String get() = title.ifBlank { name }

    val isStandalonePage: Boolean get() = target == "plugin_page"
}
