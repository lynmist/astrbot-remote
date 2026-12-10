package app.lingyun.astrbot.remote.core.net

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 裸文件传输：ZIP / JSONL 下载和附件上传都可能超过 30 秒，
 * 默认的 `callTimeout(30s)` 会把长传输掐断。
 * 下载先写 `.part` 再原子改名，失败不留半截文件。
 */
internal object Downloads {

    fun downloadClient(base: OkHttpClient): OkHttpClient = base.newBuilder()
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun uploadClient(base: OkHttpClient): OkHttpClient = base.newBuilder()
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    fun execute(http: OkHttpClient, request: Request): Response {
        val response = try {
            downloadClient(http).newCall(request).execute()
        } catch (e: IOException) {
            throw AstrException.Network(e)
        }
        if (!response.isSuccessful) {
            val code = response.code
            response.close()
            throw AstrException.HttpFailure(code, "下载失败：HTTP $code")
        }
        return response
    }

    /** 先写 `<name>.part`，完整落盘后再改名；中途失败删掉半截文件。 */
    fun write(body: ResponseBody, directory: File, filename: String): File {
        directory.mkdirs()
        val safeName = filename.substringAfterLast('/').ifBlank { "download.bin" }
        val target = File(directory, safeName)
        val part = File(directory, "$safeName.part")
        try {
            body.byteStream().use { input ->
                part.outputStream().use { output -> input.copyTo(output) }
            }
            if (!part.renameTo(target)) {
                target.delete()
                if (!part.renameTo(target)) throw IOException("无法写入 $target")
            }
            return target
        } catch (e: IOException) {
            part.delete()
            throw AstrException.Network(e)
        }
    }
}
