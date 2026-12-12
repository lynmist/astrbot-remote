package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * 聊天会话与历史。接口细节见 docs/chat-api-spec.md。
 * 会话列表带 `page`/`page_size` 时服务端返回 `{sessions,page,page_size,total}`。
 */
@Serializable
data class ChatSessionsPage(
    val sessions: List<ChatSession> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class ChatSession(
    @SerialName("session_id") val id: String = "",
    @SerialName("platform_id") val platformId: String = "webchat",
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
) {
    val title: String get() = displayName?.takeIf { it.isNotBlank() } ?: id.take(8)
}

@Serializable
data class ChatSessionDetail(
    val session: ChatSession? = null,
    val history: List<ChatMessage> = emptyList(),
    val total: Int = 0,
    @SerialName("has_more") val hasMore: Boolean = false,
)

/** `content` 是自由结构：`{type: user|bot, message: [parts], reasoning?: string}`。 */
@Serializable
data class ChatMessage(
    val id: Long = 0,
    @SerialName("sender_name") val senderName: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val content: JsonObject = JsonObject(emptyMap()),
)

/**
 * `GET /chat/views/{view_id}`：交互卡片。`html` 是视图源文件，`base_url` 是带路径令牌的基址
 * （相对资源沿它解析），`data` / `revision` 是快照，`context` 是插件名、标题与 i18n。
 */
@Serializable
data class ChatViewPayload(
    val id: String = "",
    val name: String = "",
    val target: String = "",
    val data: JsonElement? = null,
    val revision: Int? = null,
    val text: String? = null,
    val context: JsonObject? = null,
    val html: String? = null,
    @SerialName("base_url") val baseUrl: String? = null,
    @SerialName("view_metadata") val viewMetadata: JsonObject? = null,
)

/**
 * `GET /chat/configs` → `{info_list:[{id,name,path}]}`，`config_profiles.list_profiles()`
 * 把内置的 `default` 也塞在这份列表末尾（`astrbot_config_mgr.py:get_conf_list`）。
 */
@Serializable
data class ChatConfigsPayload(
    @SerialName("info_list") val infoList: List<ChatConfig> = emptyList(),
) {
    val configs: List<ChatConfig> get() = infoList
}

@Serializable
data class ChatConfig(
    val id: String = "",
    val name: String = "",
    val path: String? = null,
) {
    val title: String get() = name.ifBlank { id.ifBlank { "default" } }
}
