package app.lingyun.astrbot.remote.core.net

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 聊天里的图片要带鉴权从 `/files/{id}/content` 拉字节（返回裸图片，不是信封），
 * 所以不能把 URL 直接交给图片库。这里自己下载、解码、缓存。
 */
class AttachmentImages {

    /** 按字节数限容，避免几张 1440px 的图就把堆吃掉。 */
    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    suspend fun load(
        client: OkHttpClient,
        base: HttpUrl,
        headers: Map<String, String>,
        attachmentId: String,
    ): ImageBitmap? {
        if (attachmentId.isBlank()) return null
        cache.get(attachmentId)?.let { return it }

        val bitmap = withContext(Dispatchers.IO) {
            val url = base.newBuilder()
                .addPathSegments("api/v1/files")
                .addPathSegment(attachmentId)
                .addPathSegment("content")
                .build()
            val request = Request.Builder().url(url).apply {
                headers.forEach { (name, value) -> header(name, value) }
            }.get().build()

            runCatching {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val bytes = response.body?.bytes() ?: return@use null
                    decode(bytes)
                }
            }.getOrNull()
        } ?: return null

        cache.put(attachmentId, bitmap)
        return bitmap
    }

    /** 长边按 2 的幂降到 [MAX_EDGE] 以内，避免把手机内存打满。 */
    private fun decode(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

        var sample = 1
        var edge = maxOf(bounds.outWidth, bounds.outHeight)
        while (edge > MAX_EDGE * 2) {
            edge /= 2
            sample *= 2
        }

        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }

    private companion object {
        /** 1080 长边足够看清聊天图，再大只会让滚动掉帧。 */
        const val MAX_EDGE = 1080
        const val CACHE_BYTES = 16 * 1024 * 1024
    }
}
