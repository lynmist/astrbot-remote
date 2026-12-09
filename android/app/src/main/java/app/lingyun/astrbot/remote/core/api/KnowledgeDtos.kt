package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET /knowledge-bases` → `{items, page, page_size, total}`，需要 kb scope（管理员会话）。 */
@Serializable
data class KnowledgeListPayload(
    val items: List<KnowledgeBase> = emptyList(),
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 50,
    val total: Int = 0,
)

@Serializable
data class KnowledgeBase(
    @SerialName("kb_id") val id: String = "",
    @SerialName("kb_name") val name: String = "",
    val description: String? = null,
    val emoji: String? = null,
    @SerialName("embedding_provider_id") val embeddingProvider: String? = null,
    @SerialName("rerank_provider_id") val rerankProvider: String? = null,
    @SerialName("init_error") val initError: String? = null,
) {
    val title: String get() = name.ifBlank { id.take(8) }

    val icon: String get() = emoji?.takeIf { it.isNotBlank() } ?: "📚"
}

@Serializable
data class KnowledgeDocumentsPayload(
    val items: List<KnowledgeDocument> = emptyList(),
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 100,
    val total: Int = 0,
)

@Serializable
data class KnowledgeDocument(
    @SerialName("doc_id") val id: String = "",
    @SerialName("doc_name") val name: String = "",
    @SerialName("file_type") val fileType: String = "",
    @SerialName("file_size") val fileSize: Long = 0,
    @SerialName("chunk_count") val chunkCount: Int = 0,
)
