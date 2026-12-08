package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** `GET /logs/history` → `{logs:[{level,time,data,body,...}]}`；data 是格式化后的一整行。 */
@Serializable
data class LogHistoryPayload(
    val logs: List<LogEntry> = emptyList(),
)

@Serializable
data class LogEntry(
    val level: String = "",
    val time: Double = 0.0,
    val data: String = "",
    val body: String = "",
    @SerialName("trace_id") val traceId: String? = null,
) {
    val text: String get() = data.ifBlank { body }
}

/** `GET /trace/settings` → `{trace_enable: bool}`。 */
@Serializable
data class TraceSettings(
    @SerialName("trace_enable") val traceEnable: Boolean = false,
)

/**
 * `GET /cron/jobs` 的单项。`session`/`note` 在服务端被摊进 `payload`，
 * 但 `serialize_job` 会把 `note`/`run_at` 再提到顶层，`session` 仍要翻 payload。
 */
@Serializable
data class CronJob(
    @SerialName("job_id") val id: String = "",
    val name: String = "",
    val description: String? = null,
    @SerialName("job_type") val jobType: String = "",
    @SerialName("cron_expression") val cronExpression: String? = null,
    val timezone: String? = null,
    val enabled: Boolean = true,
    @SerialName("run_once") val runOnce: Boolean = false,
    @SerialName("next_run_time") val nextRunTime: String? = null,
    @SerialName("last_run_at") val lastRunAt: String? = null,
    @SerialName("last_error") val lastError: String? = null,
    val note: String? = null,
    val payload: JsonObject = JsonObject(emptyMap()),
) {
    val title: String get() = name.ifBlank { id.take(8) }

    /** payload 里的会话 umo，创建时的 `session` 字段就落在这里。 */
    val session: String
        get() = (payload["session"] as? JsonPrimitive)?.content.orEmpty()

    val schedule: String
        get() = when {
            runOnce -> "一次性"
            !cronExpression.isNullOrBlank() -> cronExpression
            else -> "未设置"
        }
}

/**
 * `GET /api-keys` 的单项；创建接口在同样字段上多一个 `api_key`（明文，只返回一次）。
 */
@Serializable
data class ApiKey(
    @SerialName("key_id") val id: String = "",
    val name: String = "",
    @SerialName("key_prefix") val prefix: String = "",
    val scopes: List<String> = emptyList(),
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("last_used_at") val lastUsedAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("is_revoked") val revoked: Boolean = false,
    @SerialName("is_expired") val expired: Boolean = false,
    @SerialName("api_key") val plaintext: String? = null,
) {
    val title: String get() = name.ifBlank { prefix.ifBlank { id.take(8) } }

    val status: String
        get() = when {
            revoked -> "已吊销"
            expired -> "已过期"
            else -> "可用"
        }

    val active: Boolean get() = !revoked && !expired
}
