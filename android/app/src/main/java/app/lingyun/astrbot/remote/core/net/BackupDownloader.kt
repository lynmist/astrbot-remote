package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * 备份下载返回的是 `FileResponse`（ZIP 裸字节），而且路由不挂 scope 依赖，
 * 鉴权走 `?token=<jwt>`，所以不能复用 AstrClient 的信封解码。
 */
class BackupDownloader(private val http: OkHttpClient) {

    suspend fun download(
        base: HttpUrl,
        headers: Map<String, String>,
        jwt: String,
        filename: String,
        directory: File,
    ): File = withContext(Dispatchers.IO) {
        val url = base.newBuilder()
            .addPathSegments("api/v1/backups")
            .addPathSegment(filename)
            .addQueryParameter("token", jwt)
            .build()
        val request = Request.Builder().url(url).apply {
            headers.forEach { (name, value) -> header(name, value) }
        }.get().build()

        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw AstrException.Network(e)
        }

        response.use {
            if (!it.isSuccessful) {
                throw AstrException.HttpFailure(it.code, "下载失败：HTTP ${it.code}")
            }
            val body = it.body ?: throw AstrException.Decode(IllegalStateException("下载返回为空"))
            directory.mkdirs()
            val target = File(directory, filename.substringAfterLast('/').ifBlank { "backup.zip" })
            body.byteStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target
        }
    }
}
