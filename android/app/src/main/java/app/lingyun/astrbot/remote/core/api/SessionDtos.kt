package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * `GET /sessions/rules` → 带 `rules.overrides` 与绑定配置档的 umo 列表。
 * `rule_key` 删除语义：`config_binding` 同时清绑定与覆盖，`config_overrides` 只清覆盖。
 */
@Serializable
data class SessionRulesPayload(
    val rules: List<SessionRuleItem> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 50,
)

@Serializable
data class SessionRuleItem(
    val umo: String = "",
    @SerialName("profile_id") val profileId: String? = null,
    val rules: JsonObject = JsonObject(emptyMap()),
    @SerialName("display_name") val displayName: String = "",
    val platform: String = "",
    @SerialName("message_type") val messageType: String = "",
) {
    val title: String get() = displayName.ifBlank { umo }

    val overrideCount: Int
        get() = (rules["overrides"] as? JsonObject)?.size ?: 0
}

@Serializable
data class SessionGroupsPayload(
    val groups: List<SessionGroup> = emptyList(),
)

@Serializable
data class SessionGroup(
    val id: String = "",
    val name: String = "",
    val umos: List<String> = emptyList(),
    @SerialName("umo_count") val umoCount: Int = 0,
) {
    val title: String get() = name.ifBlank { id }
}
