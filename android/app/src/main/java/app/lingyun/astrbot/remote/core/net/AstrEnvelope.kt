package app.lingyun.astrbot.remote.core.net

import kotlinx.serialization.Serializable

/**
 * AstrBot 所有 v1 接口共用的一层信封：
 * 成功 `{"status":"ok","message":"...","data":{...}}`，
 * 失败 `{"status":"error","message":"..."}`（HTTP 码由具体异常决定）。
 */
@Serializable
data class AstrEnvelope<T>(
    val status: String? = null,
    val message: String? = null,
    val data: T? = null,
)
