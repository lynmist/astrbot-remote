package app.lingyun.astrbot.remote.core.api

/** 备份文件名进 URL path，空格和中文都要编码。 */
internal fun pathSegment(value: String): String =
    java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

/** query 参数里的 umo 带 `!` 和 `:`，统一按 UTF-8 编码。 */
internal fun queryParam(value: String): String =
    java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
