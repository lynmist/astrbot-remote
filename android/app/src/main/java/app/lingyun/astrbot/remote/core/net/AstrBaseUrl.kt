package app.lingyun.astrbot.remote.core.net

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 把用户随手输入的地址收敛成一个能拼相对路径的 base URL。
 *
 * 接受这些写法：
 * - `192.168.1.5:6185`、`bot.example.com`（补 `http://`）
 * - `https://bot.example.com/astrbot`（保留反向代理子路径）
 * - `https://bot.example.com/astrbot/api/v1`、`.../api`（去掉多余的 API 前缀）
 * - 带查询串或锚点的（丢弃，避免把 `?api_key=` 拼进每个请求）
 *
 * 输出一定以 `/` 结尾，这样 `base.resolve("api/v1/stats")` 才不会吃掉子路径。
 */
object AstrBaseUrl {

    private val apiSuffixes = listOf("/api/v1", "/api")

    fun parse(raw: String): HttpUrl {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw AstrException.InvalidBaseUrl("请输入服务器地址")

        val withScheme = if (trimmed.contains("://")) trimmed else "http://$trimmed"
        val parsed = withScheme.toHttpUrlOrNull()
            ?: throw AstrException.InvalidBaseUrl("地址格式不正确：$raw")

        if (parsed.scheme != "http" && parsed.scheme != "https") {
            throw AstrException.InvalidBaseUrl("只支持 http/https：$raw")
        }

        val path = parsed.encodedPath.trimEnd('/')
        val suffix = apiSuffixes.firstOrNull { path.endsWith(it, ignoreCase = true) }
        val stripped = if (suffix != null) path.dropLast(suffix.length) else path
        val finalPath = if (stripped.isEmpty()) "/" else "$stripped/"

        return parsed.newBuilder()
            .encodedPath(finalPath)
            .query(null)
            .fragment(null)
            .build()
    }
}
