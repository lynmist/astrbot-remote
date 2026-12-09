package app.lingyun.astrbot.remote.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException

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
            val target = File(directory, filename)
            body.byteStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            return target
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
