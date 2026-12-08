package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** `POST /api/v1/files`，multipart 字段名是 `file`，返回 `attachment_id`。 */
class FileUploader(private val http: OkHttpClient) {

    suspend fun upload(
        baseUrl: HttpUrl,
        headers: Map<String, String>,
        bytes: ByteArray,
        filename: String,
        mime: String?,
    ): String = withContext(Dispatchers.IO) {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                filename,
                bytes.toRequestBody(mime?.toMediaTypeOrNull()),
            )
            .build()

        val request = Request.Builder()
            .url(baseUrl.resolve("api/v1/files") ?: throw AstrException.InvalidBaseUrl("无法拼出上传地址"))
            .post(body)
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .build()

        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw AstrException.Network(e)
        }

        response.use {
            val text = it.body?.string().orEmpty()
            if (it.code == 401) throw AstrException.Unauthorized("上传被拒绝：凭据无效")
            if (it.code == 403) throw AstrException.Forbidden("上传被拒绝：缺少 file 权限", "file")
            if (!it.isSuccessful) throw AstrException.HttpFailure(it.code, "HTTP ${it.code}")

            val payload = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
                ?: throw AstrException.Decode(IllegalStateException("上传返回无法解析"))
            val status = (payload["status"] as? kotlinx.serialization.json.JsonPrimitive)?.content
            if (status == "error") {
                throw AstrException.ApiError(
                    (payload["message"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: "上传失败",
                )
            }
            val data = payload["data"]?.jsonObject
                ?: throw AstrException.Decode(IllegalStateException("上传返回缺少 data"))
            data["attachment_id"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: throw AstrException.Decode(IllegalStateException("缺少 attachment_id"))
        }
    }
}
