package app.lingyun.astrbot.remote.ui.common

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 上传前先限一个上限：选到几百 MB 的视频时不能把 App 直接拖死。 */
private const val MAX_UPLOAD_BYTES = 32L * 1024 * 1024

/**
 * 读用户选中的文件。ActivityResult 回调跑在主线程，直接 readBytes() 会 ANR / OOM，
 * 所以统一在这里切到 IO，并限制大小。
 */
suspend fun readUriBytes(
    context: Context,
    uri: Uri,
    maxBytes: Long = MAX_UPLOAD_BYTES,
): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) return@use null
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
    }.getOrNull()
}

/** 文件名：ContentResolver 的 path 经常是 `document/1234`，取不到就用调用方给的兜底名。 */
fun displayName(uri: Uri, fallback: String): String =
    uri.lastPathSegment
        ?.substringAfterLast('/')
        ?.substringAfterLast(':')
        ?.takeIf { it.isNotBlank() }
        ?: fallback
