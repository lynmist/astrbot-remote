package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

/**
 * 裸文件出口：日志导出是 ZIP、对话导出是 JSONL，都是 `StreamingResponse` / `FileResponse`，
 * 不能走 AstrClient 的信封解码。鉴权仍用当前连接的 Cookie / X-API-Key。
 */
class FileDownloader(private val http: OkHttpClient) {

    suspend fun downloadGet(
        base: HttpUrl,
        headers: Map<String, String>,
        path: String,
        directory: File,
        filename: String,
    ): File = withContext(Dispatchers.IO) {
        execute(
            request = Request.Builder().url(resolve(base, path)).apply {
                headers.forEach { (name, value) -> header(name, value) }
            }.get().build(),
            directory = directory,
            filename = filename,
        )
    }

    suspend fun downloadPost(
        base: HttpUrl,
        headers: Map<String, String>,
        path: String,
        body: String,
        directory: File,
        filename: String,
    ): File = withContext(Dispatchers.IO) {
        execute(
            request = Request.Builder().url(resolve(base, path)).apply {
                headers.forEach { (name, value) -> header(name, value) }
            }.post(body.toRequestBody(JSON)).build(),
            directory = directory,
            filename = filename,
        )
    }

    private fun resolve(base: HttpUrl, path: String): HttpUrl =
        base.resolve(path.removePrefix("/")) ?: throw AstrException.InvalidBaseUrl("$base 无法拼出 $path")

    private fun execute(request: Request, directory: File, filename: String): File {
        Downloads.execute(http, request).use { response ->
            val body = response.body ?: throw AstrException.Decode(IllegalStateException("下载返回为空"))
            return Downloads.write(body, directory, filename)
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
