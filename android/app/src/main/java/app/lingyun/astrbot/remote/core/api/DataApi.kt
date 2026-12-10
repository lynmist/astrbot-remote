package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface DataEndpoints {

    suspend fun sessionRules(page: Int = 1, pageSize: Int = 50, search: String? = null): SessionRulesPayload

    /** `rule_key` 省略时只清覆盖；`config_binding` 会连配置档绑定一起清掉。 */
    suspend fun deleteSessionRule(umo: String, ruleKey: String?)

    suspend fun sessionGroups(): List<SessionGroup>

    suspend fun createSessionGroup(name: String)

    suspend fun deleteSessionGroup(groupId: String)

    suspend fun knowledgeBases(page: Int = 1, pageSize: Int = 50): KnowledgeListPayload

    /** 创建只关心是否成功，返回结构各版本有出入，按原始 JSON 收。 */
    suspend fun createKnowledgeBase(
        name: String,
        embeddingProviderId: String,
        description: String?,
        emoji: String?,
    )

    suspend fun deleteKnowledgeBase(kbId: String)

    suspend fun knowledgeDocuments(
        kbId: String,
        page: Int = 1,
        pageSize: Int = 100,
    ): KnowledgeDocumentsPayload

    suspend fun deleteKnowledgeDocument(kbId: String, docId: String)

    suspend fun conversations(
        page: Int = 1,
        pageSize: Int = 20,
        platform: String? = null,
        keyword: String? = null,
    ): ConversationsPage

    suspend fun conversationFilterOptions(): List<ConversationBot>

    suspend fun conversationDetail(cid: String, userId: String): ConversationDetail

    suspend fun renameConversation(cid: String, userId: String, title: String)

    suspend fun deleteConversation(cid: String, userId: String)

    /** 插件配置 `_special: umo` 的候选：最近活跃的会话。 */
    suspend fun activeUmos(): ActiveUmosPayload

    /** 插件配置 `_special: sender_id` 的候选，先取最近 50 条。 */
    suspend fun sessionSenders(limit: Int = 50): List<SessionSender>

    /** 只用来探测 `file` scope：随便取一个不存在的附件 id，403 才是没权限。 */
    suspend fun fileScopeProbe()
}

internal class DataApi(private val client: AstrClient) : DataEndpoints {

    override suspend fun sessionRules(page: Int, pageSize: Int, search: String?): SessionRulesPayload {
        val query = buildString {
            append("page=").append(page)
            append("&page_size=").append(pageSize)
            search?.takeIf { it.isNotBlank() }?.let { append("&search=").append(queryParam(it)) }
        }
        return client.get(
            path = "api/v1/sessions/rules?$query",
            serializer = SessionRulesPayload.serializer(),
            scope = "data",
        )
    }

    override suspend fun deleteSessionRule(umo: String, ruleKey: String?) {
        client.post(
            path = "api/v1/sessions/rules/delete",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("umo", JsonPrimitive(umo))
                    ruleKey?.takeIf { it.isNotBlank() }?.let { put("rule_key", JsonPrimitive(it)) }
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "data",
        )
    }

    override suspend fun sessionGroups(): List<SessionGroup> = client.get(
        path = "api/v1/session-groups",
        serializer = SessionGroupsPayload.serializer(),
        scope = "data",
    ).groups

    override suspend fun createSessionGroup(name: String) {
        client.post(
            path = "api/v1/session-groups",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("name", JsonPrimitive(name)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "data",
        )
    }

    override suspend fun deleteSessionGroup(groupId: String) {
        client.delete(
            path = "api/v1/session-groups/${pathSegment(groupId)}",
            serializer = JsonObject.serializer(),
            scope = "data",
        )
    }

    override suspend fun knowledgeBases(page: Int, pageSize: Int): KnowledgeListPayload = client.get(
        path = "api/v1/knowledge-bases?page=$page&page_size=$pageSize",
        serializer = KnowledgeListPayload.serializer(),
        scope = "kb",
    )

    override suspend fun createKnowledgeBase(
        name: String,
        embeddingProviderId: String,
        description: String?,
        emoji: String?,
    ) {
        client.post(
            path = "api/v1/knowledge-bases",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("kb_name", JsonPrimitive(name))
                    put("embedding_provider_id", JsonPrimitive(embeddingProviderId))
                    description?.takeIf { it.isNotBlank() }?.let { put("description", JsonPrimitive(it)) }
                    emoji?.takeIf { it.isNotBlank() }?.let { put("emoji", JsonPrimitive(it)) }
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "kb",
        )
    }

    override suspend fun deleteKnowledgeBase(kbId: String) {
        client.delete(
            path = "api/v1/knowledge-bases/${pathSegment(kbId)}",
            serializer = JsonObject.serializer(),
            scope = "kb",
        )
    }

    override suspend fun knowledgeDocuments(
        kbId: String,
        page: Int,
        pageSize: Int,
    ): KnowledgeDocumentsPayload = client.get(
        path = "api/v1/knowledge-bases/${pathSegment(kbId)}/documents?page=$page&page_size=$pageSize",
        serializer = KnowledgeDocumentsPayload.serializer(),
        scope = "kb",
    )

    override suspend fun deleteKnowledgeDocument(kbId: String, docId: String) {
        client.delete(
            path = "api/v1/knowledge-bases/${pathSegment(kbId)}/documents/${pathSegment(docId)}",
            serializer = JsonObject.serializer(),
            scope = "kb",
        )
    }

    override suspend fun conversations(
        page: Int,
        pageSize: Int,
        platform: String?,
        keyword: String?,
    ): ConversationsPage {
        val query = buildString {
            append("page=").append(page)
            append("&page_size=").append(pageSize)
            append("&include_history=false")
            platform?.takeIf { it.isNotBlank() }?.let { append("&platforms=").append(queryParam(it)) }
            keyword?.takeIf { it.isNotBlank() }?.let { append("&keyword=").append(queryParam(it)) }
        }
        return client.get(
            path = "api/v1/conversations?$query",
            serializer = ConversationsPage.serializer(),
            scope = "data",
        )
    }

    override suspend fun conversationFilterOptions(): List<ConversationBot> = client.get(
        path = "api/v1/conversations/filter-options",
        serializer = ConversationFilterOptions.serializer(),
        scope = "data",
    ).bots

    override suspend fun conversationDetail(cid: String, userId: String): ConversationDetail = client.get(
        path = "api/v1/conversations/${pathSegment(cid)}?user_id=${queryParam(userId)}",
        serializer = ConversationDetail.serializer(),
        scope = "data",
    )

    override suspend fun renameConversation(cid: String, userId: String, title: String) {
        client.patch(
            path = "api/v1/conversations/${pathSegment(cid)}?user_id=${queryParam(userId)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("title", JsonPrimitive(title)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "data",
        )
    }

    override suspend fun deleteConversation(cid: String, userId: String) {
        client.delete(
            path = "api/v1/conversations/${pathSegment(cid)}?user_id=${queryParam(userId)}",
            serializer = JsonObject.serializer(),
            scope = "data",
        )
    }

    override suspend fun activeUmos(): ActiveUmosPayload = client.get(
        path = "api/v1/sessions/active-umos",
        serializer = ActiveUmosPayload.serializer(),
        scope = "data",
    )

    override suspend fun sessionSenders(limit: Int): List<SessionSender> = client.get(
        path = "api/v1/sessions/senders?limit=$limit&page=1",
        serializer = SessionSendersPayload.serializer(),
        scope = "data",
    ).senders

    override suspend fun fileScopeProbe() {
        client.get(
            path = "api/v1/files/__probe__",
            serializer = JsonObject.serializer(),
            scope = "file",
        )
    }
}
