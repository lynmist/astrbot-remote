package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * 两个 multipart 入口：聊天附件 `POST /files` 和插件本地安装 `POST /plugins/install/upload`，
 * 字段名都是 `file`，返回都是 JSON 信封。
 */
class FileUploader(private val http: OkHttpClient) {

    suspend fun upload(
        baseUrl: HttpUrl,
        headers: Map<String, String>,
        bytes: ByteArray,
        filename: String,
        mime: String?,
    ): String = withContext(Dispatchers.IO) {
        val payload = post(baseUrl, headers, "api/v1/files", bytes, filename, mime, "file")
        val data = payload["data"]?.jsonObject
            ?: throw AstrException.Decode(IllegalStateException("上传返回缺少 data"))
        data["attachment_id"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: throw AstrException.Decode(IllegalStateException("缺少 attachment_id"))
    }

    /** 插件 ZIP 安装；成功时返回服务端的 message（通常是“安装成功”一类）。 */
    suspend fun uploadPluginZip(
        baseUrl: HttpUrl,
        headers: Map<String, String>,
        bytes: ByteArray,
        filename: String,
    ): String = withContext(Dispatchers.IO) {
        val payload = post(baseUrl, headers, "api/v1/plugins/install/upload", bytes, filename, "application/zip", "plugin")
        (payload["message"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: "安装成功"
    }

    /** Skill ZIP 安装：`POST /skills`，字段名 `file`，服务端只接受 .zip，返回安装后的名字。 */
    suspend fun uploadSkillZip(
        baseUrl: HttpUrl,
        headers: Map<String, String>,
        bytes: ByteArray,
        filename: String,
    ): String = withContext(Dispatchers.IO) {
        val payload = post(baseUrl, headers, "api/v1/skills", bytes, filename, "application/zip", "skill")
        (payload["data"] as? JsonObject)
            ?.get("name")
            ?.let { (it as? JsonPrimitive)?.content }
            ?.takeIf { it.isNotBlank() }
            ?: "安装完成"
    }

    /** 备份直传（`POST /backups/upload`，multipart 字段也是 file）。 */
    suspend fun uploadBackup(
        baseUrl: HttpUrl,
        headers: Map<String, String>,
        bytes: ByteArray,
        filename: String,
    ): String = withContext(Dispatchers.IO) {
        val payload = post(baseUrl, headers, "api/v1/backups/upload", bytes, filename, "application/zip", "system")
        (payload["message"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: "已上传"
    }

    /** 知识库文档上传：multipart 字段名是 `file`，kb_id 在路径里。 */
    suspend fun uploadKnowledgeDocument(
        baseUrl: HttpUrl,
        headers: Map<String, String>,
        kbId: String,
        bytes: ByteArray,
        filename: String,
    ): String = withContext(Dispatchers.IO) {
        val payload = post(
            baseUrl,
            headers,
            "api/v1/knowledge-bases/$kbId/documents",
            bytes,
            filename,
            null,
            "kb",
        )
        (payload["message"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: "已上传"
    }

    /**
     * 插件 `file` 字段上传：`POST /plugins/config-files?plugin_id=&config_key=`，multipart 字段 `file`。
     * 返回服务端落盘后的相对路径列表。
     */
    suspend fun uploadPluginConfigFile(
        baseUrl: HttpUrl,
        headers: Map<String, String>,
        pluginId: String,
        configKey: String,
        bytes: ByteArray,
        filename: String,
    ): List<String> = withContext(Dispatchers.IO) {
        val payload = post(
            baseUrl = baseUrl,
            headers = headers,
            path = "api/v1/plugins/config-files",
            bytes = bytes,
            filename = filename,
            mime = null,
            scope = "plugin",
            query = mapOf("plugin_id" to pluginId, "config_key" to configKey),
        )
        val data = payload["data"]?.jsonObject
        val uploaded = (data?.get("uploaded") as? JsonArray)
            .orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.content }
        if (uploaded.isEmpty()) {
            val errors = (data?.get("errors") as? JsonArray)
                .orEmpty()
                .joinToString("；") { (it as? JsonPrimitive)?.content.orEmpty() }
            throw AstrException.ApiError(errors.ifBlank { "上传失败" })
        }
        uploaded
    }

    private fun post(
        baseUrl: HttpUrl,
        headers: Map<String, String>,
        path: String,
        bytes: ByteArray,
        filename: String,
        mime: String?,
        scope: String,
        query: Map<String, String> = emptyMap(),
    ): JsonObject {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                filename,
                bytes.toRequestBody(mime?.toMediaTypeOrNull()),
            )
            .build()

        val url = baseUrl.resolve(path)
            ?.newBuilder()
            ?.apply { query.forEach { (name, value) -> addQueryParameter(name, value) } }
            ?.build()
            ?: throw AstrException.InvalidBaseUrl("无法拼出上传地址")

        val request = Request.Builder()
            .url(url)
            .post(body)
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .build()

        val response = try {
            // 附件/插件/Skill 包都可能超过默认 30 秒的 callTimeout，上传单独放宽。
            Downloads.uploadClient(http).newCall(request).execute()
        } catch (e: IOException) {
            throw AstrException.Network(e)
        }

        response.use {
            val text = it.body?.string().orEmpty()
            if (it.code == 401) throw AstrException.Unauthorized("上传被拒绝：凭据无效")
            if (it.code == 403) throw AstrException.Forbidden("上传被拒绝：缺少 $scope 权限", scope)
            if (!it.isSuccessful) throw AstrException.HttpFailure(it.code, "HTTP ${it.code}")

            val payload = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
                ?: throw AstrException.Decode(IllegalStateException("上传返回无法解析"))
            val status = (payload["status"] as? JsonPrimitive)?.content
            if (status == "error") {
                throw AstrException.ApiError(
                    (payload["message"] as? JsonPrimitive)?.content ?: "上传失败",
                )
            }
            return payload
        }
    }
}
