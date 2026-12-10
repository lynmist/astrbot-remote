package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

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

        Downloads.execute(http, request).use {
            val body = it.body ?: throw AstrException.Decode(IllegalStateException("下载返回为空"))
            return@withContext Downloads.write(body, directory, filename)
        }
    }
}
