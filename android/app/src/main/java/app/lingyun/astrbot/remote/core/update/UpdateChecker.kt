package app.lingyun.astrbot.remote.core.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** GitHub 上最新一个 Release；[version] 为空表示还没有发布过 Release。 */
data class LatestRelease(val version: String, val publishedAt: String)

@Serializable
private data class GithubRelease(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("published_at") val publishedAt: String = "",
)

/**
 * 更新检查从 UI 里搬出来：复用注入的 OkHttp 与序列化，不再手写 HttpURLConnection + 正则。
 * 网络失败返回 null，404（还没有 Release）返回空版本。
 */
class UpdateChecker(
    private val http: OkHttpClient,
    private val userAgent: String,
    private val releaseApi: String = RELEASE_API,
) {

    suspend fun latest(): LatestRelease? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(releaseApi)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", userAgent)
            .get()
            .build()
        try {
            http.newCall(request).execute().use { response ->
                if (response.code == 404) return@withContext LatestRelease("", "")
                if (!response.isSuccessful) return@withContext null
                val text = response.body?.string() ?: return@withContext null
                val release = runCatching {
                    JSON.decodeFromString(GithubRelease.serializer(), text)
                }.getOrNull() ?: return@withContext null
                LatestRelease(
                    version = release.tagName.removePrefix("v"),
                    publishedAt = release.publishedAt.take(10),
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        private const val RELEASE_API = "https://api.github.com/repos/lynmist/astrbot-remote/releases/latest"
        private val JSON = Json { ignoreUnknownKeys = true }

        /** 只比较数字段；`1.2.0` > `1.1.9`，格式不认识的部分忽略。 */
        fun isNewer(latest: String, current: String): Boolean {
            fun parts(value: String) = value.split('.').mapNotNull { it.toIntOrNull() }
            val a = parts(latest)
            val b = parts(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}
