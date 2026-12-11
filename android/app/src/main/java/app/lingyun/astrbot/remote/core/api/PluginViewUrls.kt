package app.lingyun.astrbot.remote.core.api

import okhttp3.HttpUrl

/**
 * 插件 WebView 用到的两段地址逻辑，单独放这里便于单测：
 * 入口配置给的是 `/api/v1/...` 绝对路径，反代部署时 baseUrl 还带子路径。
 */

/** 入口配置里的 `content_path` → WebView 实际加载的地址（保留子路径，补 theme）。 */
internal fun pluginViewUrl(baseUrl: HttpUrl, contentPath: String, dark: Boolean): HttpUrl {
    val path = contentPath.trim().removePrefix("/")
    require(path.isNotEmpty()) { "插件页面没有内容地址" }
    val resolved = baseUrl.resolve(path) ?: throw IllegalArgumentException("插件页面地址无效：$contentPath")
    return resolved.newBuilder()
        .addQueryParameter("theme", if (dark) "dark" else "light")
        .build()
}

/**
 * 插件视图的 Web API 路径：`/api/v1/plugins/extensions/{plugin}/{endpoint}`。
 * endpoint 由插件页面提供，按官方 bridge 的规则做白名单校验（拒绝 `..`、scheme、query）。
 */
internal fun pluginExtensionPath(pluginId: String, endpoint: String): String {
    val trimmed = endpoint.trim().trimStart('/')
    require(trimmed.isNotEmpty()) { "插件接口不能为空" }
    require(!trimmed.contains('\\') && !trimmed.contains("://") && '?' !in trimmed && '#' !in trimmed) {
        "插件接口地址不合法：$endpoint"
    }
    val segments = trimmed.split('/')
    require(segments.none { it.isEmpty() || it == "." || it == ".." }) { "插件接口地址不合法：$endpoint" }
    return buildString {
        append("api/v1/plugins/extensions/")
        append(pathSegment(pluginId))
        append('/')
        append(segments.joinToString("/") { pathSegment(it) })
    }
}
