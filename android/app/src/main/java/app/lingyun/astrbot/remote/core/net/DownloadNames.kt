package app.lingyun.astrbot.remote.core.net

import java.net.URLDecoder

/**
 * 从 `Content-Disposition` 里取文件名。服务端可能给 `filename*=UTF-8''...`（RFC 5987）
 * 或普通 `filename="..."`；两者都没有时用调用方给的兜底。
 */
internal fun downloadFileName(headerValue: String?, fallback: String = "download.bin"): String {
    val header = headerValue?.trim().orEmpty()
    val encoded = Regex("""filename\*\s*=\s*UTF-8''([^;]+)""", RegexOption.IGNORE_CASE)
        .find(header)
        ?.groupValues
        ?.getOrNull(1)
        ?.trim()
        ?.trim('"')
    val plain = Regex("""filename\s*=\s*(?:"([^"]*)"|([^;]+))""", RegexOption.IGNORE_CASE)
        .find(header)
        ?.let { match -> match.groupValues.getOrNull(1)?.ifBlank { match.groupValues[2] } }
        ?.trim()
        ?.trim('"')
    val raw = encoded?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
        ?: plain
        ?: return fallback
    val name = raw.substringAfterLast('/').substringAfterLast('\\')
        .map { char -> if (char >= ' ' && char !in "\\/:*?\"<>|") char else '_' }
        .joinToString("")
        .trim()
        .trim('.')
    return name.ifBlank { fallback }
}
