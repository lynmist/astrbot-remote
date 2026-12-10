package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `GET /conversations` 是平台/WebChat 的历史库，和聊天页的 `/chat/sessions` 不是同一套数据。
 * 列表项默认带 `history`（JSON 字符串），App 端请求时传 `include_history=false` 只拿元数据。
 */
@Serializable
data class ConversationsPage(
    val conversations: List<ConversationSummary> = emptyList(),
    val pagination: ConversationPagination = ConversationPagination(),
)

@Serializable
data class ConversationPagination(
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 20,
    val total: Int = 0,
    @SerialName("total_pages") val totalPages: Int = 1,
)

@Serializable
data class ConversationSummary(
    @SerialName("platform_id") val platformId: String = "",
    @SerialName("user_id") val userId: String = "",
    val cid: String = "",
    val title: String? = null,
    @SerialName("persona_id") val personaId: String? = null,
    @SerialName("token_usage") val tokenUsage: Long = 0,
    @SerialName("created_at") val createdAt: Long = 0,
    @SerialName("updated_at") val updatedAt: Long = 0,
    @SerialName("umo_info") val umoInfo: UmoInfo? = null,
) {
    val label: String get() = title?.takeIf { it.isNotBlank() } ?: cid.take(8)

    val source: String
        get() = umoInfo?.displayName?.takeIf { it.isNotBlank() }
            ?: umoInfo?.umo.orEmpty().ifBlank { platformId }
}

@Serializable
data class UmoInfo(
    val umo: String = "",
    val platform: String = "",
    @SerialName("message_type") val messageType: String = "",
    @SerialName("session_id") val sessionId: String = "",
    @SerialName("auto_name") val autoName: String = "",
    @SerialName("user_alias") val userAlias: String = "",
    @SerialName("display_name") val displayName: String = "",
) {
    /** 选择器展示名：显示名 → 用户别名 → 自动名 → 原始 umo。 */
    val title: String
        get() = displayName.ifBlank { userAlias.ifBlank { autoName.ifBlank { umo } } }
}

@Serializable
data class ConversationDetail(
    @SerialName("user_id") val userId: String = "",
    val cid: String = "",
    val title: String? = null,
    @SerialName("persona_id") val personaId: String? = null,
    /** 上下文数组的 JSON 字符串：`[{role, content}, …]`。 */
    val history: String? = null,
    @SerialName("created_at") val createdAt: Long = 0,
    @SerialName("updated_at") val updatedAt: Long = 0,
    @SerialName("umo_info") val umoInfo: UmoInfo? = null,
)

@Serializable
data class ConversationFilterOptions(
    val bots: List<ConversationBot> = emptyList(),
)

@Serializable
data class ConversationBot(
    val id: String = "",
    val type: String = "",
)
