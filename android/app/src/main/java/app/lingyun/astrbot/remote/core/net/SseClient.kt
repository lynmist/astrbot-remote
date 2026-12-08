package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.Dispatchers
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

        val client = http.newBuilder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw AstrException.HttpFailure(response.code, "HTTP ${response.code}")
            }
            val source = response.body?.source() ?: return@use
            while (!source.exhausted()) {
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
