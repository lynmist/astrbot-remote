package app.lingyun.astrbot.remote.ui.chat

import app.lingyun.astrbot.remote.core.api.WorkbenchPage
import app.lingyun.astrbot.remote.core.api.WorkbenchView
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 工作台标题跟 WebUI 一样按 i18n 解析：当前语言 → zh-CN → en-US；
 * `i18n_key` 形如 `views.dashboard`，取不到就回退到 metadata 标题。
 */
internal fun workbenchTitle(
    i18n: JsonObject?,
    i18nKey: String?,
    fallback: String,
    locale: String = "zh-CN",
): String {
    val key = i18nKey?.takeIf { it.isNotBlank() } ?: return fallback
    // i18n_key 是 `views.<name>`，标题在它的 `.title` 下。
    val path = "$key.title".split('.')
    for (candidate in listOf(locale, "zh-CN", "en-US").distinct()) {
        val root = i18n?.get(candidate) as? JsonObject ?: continue
        val value = path.fold(root as JsonElement?) { current, part ->
            (current as? JsonObject)?.get(part)
        }
        val text = (value as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        if (text != null) return text
    }
    return fallback
}

internal fun WorkbenchView.displayTitleLocalized(locale: String = "zh-CN"): String =
    workbenchTitle(i18n, i18nKey, displayTitle, locale)

internal fun WorkbenchPage.displayTitleLocalized(pluginI18n: JsonObject?, locale: String = "zh-CN"): String =
    workbenchTitle(pluginI18n, i18nKey, title.ifBlank { name }, locale)
