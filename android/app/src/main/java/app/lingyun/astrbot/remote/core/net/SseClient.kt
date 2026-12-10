package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * 只处理 AstrBot 的聊天 SSE：一行一个 `data: {json}`，`:` 开头是心跳。
 * 读超时设为 0，因为空闲时只有心跳，任何固定超时都会把长回答掐断。
 */
class SseClient(private val http: OkHttpClient) {

    fun post(url: String, body: String, headers: Map<String, String>): Flow<String> =
        stream(
            Request.Builder()
                .url(url)
                .post(body.toRequestBody(JSON)),
            headers,
        )

    /** 断线续传用：`GET /chat/runs/{run_id}/stream`。 */
    fun get(url: String, headers: Map<String, String>): Flow<String> =
        stream(Request.Builder().url(url).get(), headers)

    private fun stream(builder: Request.Builder, headers: Map<String, String>): Flow<String> = flow {
        val request = builder
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .build()

        // callTimeout 必须一起清掉：它包住整个响应体读取，30 秒一到长回答会被直接掐断。
        val client = http.newBuilder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                when (response.code) {
                    401 -> throw AstrException.Unauthorized("流式请求被拒绝：凭据无效")
                    403 -> throw AstrException.Forbidden("流式请求被拒绝：缺少 chat 权限", "chat")
                    else -> throw AstrException.HttpFailure(response.code, "HTTP ${response.code}")
                }
            }
            val source = response.body?.source() ?: return@use
            while (!source.exhausted()) {
                // 服务端会定期发 `:` 心跳；每读一行检查一次取消，离开页面后不再挂着连接。
                currentCoroutineContext().ensureActive()
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val payload = line.removePrefix("data:").trim()
                if (payload.isEmpty()) continue
                emit(payload)
            }
        }
    }.flowOn(Dispatchers.IO)

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
