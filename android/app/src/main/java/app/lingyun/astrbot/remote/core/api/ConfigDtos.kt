package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * `GET /system-config` → `{config, metadata, server_utc_time, server_utc_offset_minutes}`。
 * `metadata` 里的 description 是 i18n key，App 端只当参考，不拿它做表单标题。
 */
@Serializable
data class SystemConfigPayload(
    val config: JsonObject = JsonObject(emptyMap()),
    val metadata: JsonObject? = null,
    @SerialName("server_utc_time") val serverTime: String? = null,
    @SerialName("server_utc_offset_minutes") val offsetMinutes: Int = 0,
)

/** `GET /config-profiles/{id}` → `{config, metadata}`。 */
@Serializable
data class ConfigProfilePayload(
    val config: JsonObject = JsonObject(emptyMap()),
    val metadata: JsonObject? = null,
)

/** `POST /config-profiles` → `{conf_id}`。 */
@Serializable
data class ConfigProfileCreated(
    @SerialName("conf_id") val configId: String = "",
)

/** `GET /config-routes` → `{routing: {umo: conf_id}}`。 */
@Serializable
data class ConfigRoutesPayload(
    val routing: Map<String, String> = emptyMap(),
)
