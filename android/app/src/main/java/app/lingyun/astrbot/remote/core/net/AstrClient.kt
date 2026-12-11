package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 一个连接的 HTTP 出口。只做三件事：拼 URL、带凭据、把 HTTP/JSON 的失败翻译成 [AstrException]。
 * 业务语义（stats、plugins…）放在各自的 Api 类里，方便用 MockWebServer 单独测。
 */
class AstrClient(
    val baseUrl: HttpUrl,
    private val credential: AstrCredential,
    private val http: OkHttpClient = defaultHttpClient(),
) {

    suspend fun <T> get(
        path: String,
        serializer: KSerializer<T>,
        scope: String? = null,
    ): T = execute("GET", path, null, serializer, scope).data

    suspend fun <T> post(
        path: String,
        body: String?,
        serializer: KSerializer<T>,
        scope: String? = null,
    ): T = execute("POST", path, body, serializer, scope).data

    /** 登录要读 `Set-Cookie`，所以保留响应头；[headers] 用于带上设备信任 cookie。 */
    suspend fun <T> postWithHeaders(
        path: String,
        body: String?,
        serializer: KSerializer<T>,
        scope: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): AstrResponse<T> = execute("POST", path, body, serializer, scope, headers)
    suspend fun <T> patch(
        path: String,
        body: String?,
        serializer: KSerializer<T>,
        scope: String? = null,
    ): T = execute("PATCH", path, body, serializer, scope).data

    suspend fun <T> put(
        path: String,
        body: String?,
        serializer: KSerializer<T>,
        scope: String? = null,
    ): T = execute("PUT", path, body, serializer, scope).data

    suspend fun <T> delete(
        path: String,
        serializer: KSerializer<T>,
        scope: String? = null,
        body: String? = null,
    ): T = execute("DELETE", path, body, serializer, scope).data

    private suspend fun <T> execute(
        method: String,
        path: String,
        body: String?,
        serializer: KSerializer<T>,
        scope: String?,
        headers: Map<String, String> = emptyMap(),
    ): AstrResponse<T> = withContext(Dispatchers.IO) {
        val url = baseUrl.resolve(path.removePrefix("/"))
            ?: throw AstrException.InvalidBaseUrl("$baseUrl 无法拼出 $path")

        val builder = Request.Builder().url(url)
        when (credential) {
            // 不用 `Authorization: Bearer` 送 Key：服务端见到 Bearer 会先走 JWT 分支，
            // Key 只是兜底重试；`X-API-Key` 才是明确的 key 通道。
            is AstrCredential.ApiKey -> builder.header("X-API-Key", credential.key)
            is AstrCredential.Session -> builder.header("Cookie", "$JWT_COOKIE=${credential.jwt}")
            AstrCredential.None -> Unit
        }
        headers.forEach { (name, value) -> builder.header(name, value) }
        when (method) {
            "GET" -> builder.get()
            "PATCH" -> builder.patch((body ?: "").toRequestBody(JSON_MEDIA))
            "PUT" -> builder.put((body ?: "").toRequestBody(JSON_MEDIA))
            "DELETE" -> if (body == null) builder.delete() else builder.delete(body.toRequestBody(JSON_MEDIA))
            else -> builder.post((body ?: "").toRequestBody(JSON_MEDIA))
        }

        val response = try {
            await(http.newCall(builder.build()))
        } catch (e: IOException) {
            throw AstrException.Network(e)
        }

        response.use {
            val text = try {
                it.body?.string().orEmpty()
            } catch (e: IOException) {
                throw AstrException.Network(e)
            }
            val serverMessage = errorMessage(text)

            when {
                it.code == 401 -> throw AstrException.Unauthorized(
                    serverMessage ?: "API Key 无效或已过期",
                )

                it.code == 403 -> throw AstrException.Forbidden(
                    serverMessage ?: "当前凭据没有访问权限",
                    scope,
                )

                !it.isSuccessful -> throw AstrException.HttpFailure(
                    it.code,
                    serverMessage ?: "HTTP ${it.code}",
                )
            }

            val envelope = try {
                json.decodeFromString(AstrEnvelope.serializer(serializer), text)
            } catch (e: Exception) {
                throw AstrException.Decode(e)
            }

            if (envelope.status?.equals("error", ignoreCase = true) == true) {
                throw AstrException.ApiError(envelope.message ?: "服务器拒绝了这次请求")
            }

            val data = envelope.data ?: throw AstrException.Decode(IllegalStateException("data 为空"))
            AstrResponse(data, it.headers)
        }
    }

    /** 错误体也是信封，尽量把 `message` 抠出来给 UI 用；抠不出就返回 null。 */
    private fun errorMessage(text: String): String? = runCatching {
        val obj = json.parseToJsonElement(text) as? JsonObject ?: return@runCatching null
        (obj["message"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
    }.getOrNull()

    /**
     * 用回调式 enqueue 而不是阻塞 execute：协程被取消时能立刻 `call.cancel()`，
     * 离开页面不会把连接和线程一直占着（阻塞版要等满 readTimeout）。
     */
    private suspend fun await(call: Call): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                // resume 和取消可能同时发生；取消赢了就由 onCancellation 关掉响应体，
                // 否则响应体永远没人 close（连接一直占着）。
                cont.resume(response) { _, value, _ -> value.close() }
            }
        })
    }

    companion object {
        const val JWT_COOKIE = "astrbot_dashboard_jwt"

        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            // 请求体要带全字段：`trust_device_flag: true` 和 `enabled: false` 都是默认值，
            // 不写 encodeDefaults 就会被序列化器悄悄省掉。
            encodeDefaults = true
        }

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}

data class AstrResponse<T>(val data: T, val headers: Headers)
