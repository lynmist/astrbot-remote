package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** `GET /api/v1/bots`：data 是 `{bots:[...]}`，元素就是 config 里的 platform 项。 */
@Serializable
data class BotsPayload(
    val bots: List<BotConfig> = emptyList(),
)

@Serializable
data class BotConfig(
    val id: String = "",
    val type: String = "",
    /** 服务端字段就叫 `enable`，不是 `enabled`。 */
    val enable: Boolean = false,
    val name: String? = null,
) {
    val title: String
        get() = name?.takeIf { it.isNotBlank() } ?: id
}

/** `GET /api/v1/bot-types`：类型清单 + 每种的配置 schema。 */
@Serializable
data class BotTypesPayload(
    @SerialName("bot_types") val botTypes: List<BotType> = emptyList(),
)

@Serializable
data class BotType(
    val type: String = "",
    val id: String = "",
    val description: String = "",
    @SerialName("display_name") val displayName: String = "",
    /** 表单字段描述，schema 表单接进来时直接用。 */
    val schema: JsonObject? = null,
    @SerialName("default_config") val defaultConfig: JsonObject? = null,
) {
    val title: String
        get() = displayName.takeIf { it.isNotBlank() } ?: type
}

/** `PATCH /api/v1/bots/{id}/enabled` 的请求体。 */
@Serializable
data class EnabledPatch(
    val enabled: Boolean,
)

/** `GET /api/v1/bots/by-id?bot_id=`：返回 `{bot: {...}}`，原样保留所有适配器字段。 */
@Serializable
data class BotPayload(
    val bot: JsonObject = JsonObject(emptyMap()),
)
