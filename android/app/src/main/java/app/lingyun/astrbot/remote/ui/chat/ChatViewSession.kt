package app.lingyun.astrbot.remote.ui.chat

import app.lingyun.astrbot.remote.core.api.ChatViewPayload
import app.lingyun.astrbot.remote.core.conn.AstrSession
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.ui.plugins.PluginPageSession
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** `/chat/views/{id}` → WebView 宿主需要的 session；独立页和消息内嵌共用。 */
internal fun chatViewPage(payload: ChatViewPayload, session: AstrSession, requestedId: String): PluginPageSession {
    val contentPath = payload.baseUrl?.takeIf { it.isNotBlank() }
        ?: throw AstrException.ApiError("卡片没有资源地址")
    val html = payload.html?.takeIf { it.isNotBlank() }
        ?: throw AstrException.ApiError("卡片没有 HTML")
    val context = payload.context
    return PluginPageSession(
        pluginId = context.string("pluginName") ?: payload.name,
        pluginTitle = context.string("displayName") ?: payload.name,
        viewName = context.string("pageName") ?: payload.name,
        viewTitle = context.string("pageTitle") ?: payload.name,
        contentPath = contentPath,
        baseUrl = session.baseUrl,
        headers = session.headers,
        http = session.http,
        certFingerprint = session.profile.certFingerprint,
        target = "chat_message",
        inlineHtml = html,
        viewId = payload.id.ifBlank { requestedId },
        viewData = payload.data,
        viewRevision = payload.revision,
        i18n = context?.get("i18n") as? JsonObject,
    )
}

private fun JsonObject?.string(key: String): String? =
    (this?.get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
