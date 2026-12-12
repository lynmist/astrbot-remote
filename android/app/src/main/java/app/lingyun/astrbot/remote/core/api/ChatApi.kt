package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface ChatEndpoints {

    suspend fun chatSessions(): ChatSessionsPage

    suspend fun chatSession(sessionId: String): ChatSessionDetail

    /** 停止只发一次请求；流不会立刻关，服务端会让 run 自己发 end。 */
    suspend fun stopChatSession(sessionId: String)

    suspend fun renameChatSession(sessionId: String, name: String)

    suspend fun deleteChatSession(sessionId: String)

    /** 配置档列表；`id = "default"` 表示服务端当前配置，发消息时不必带 config_id。 */
    suspend fun chatConfigs(): List<ChatConfig>

    /** 交互卡片：HTML、令牌基址、上下文与当前快照；动作走 `POST /chat/views/{id}/actions`。 */
    suspend fun chatView(viewId: String): ChatViewPayload

    /** 常驻工作台的插件页面列表（`target=chat_workbench_with_launcher`）。 */
    suspend fun workbenchViews(): List<WorkbenchView>

    /** 工作台页面入口配置：`content_path` + 插件上下文。 */
    suspend fun workbenchView(pluginName: String, viewName: String): WorkbenchViewEntry

    /** 已配置的平台适配器 id；离线也算，真正发送时服务端才校验是否在跑。 */
    suspend fun imBots(): List<String>

    /** 只发纯文本，`umo` 形如 `qq-main:GroupMessage:123456`。 */
    suspend fun sendImMessage(umo: String, message: String)
}

internal class ChatApi(private val client: AstrClient) : ChatEndpoints {

    override suspend fun chatSessions(): ChatSessionsPage = client.get(
        path = "api/v1/chat/sessions?page=1&page_size=50",
        serializer = ChatSessionsPage.serializer(),
        scope = "chat",
    )

    override suspend fun chatSession(sessionId: String): ChatSessionDetail = client.get(
        path = "api/v1/chat/sessions/$sessionId?page=1&page_size=200",
        serializer = ChatSessionDetail.serializer(),
        scope = "chat",
    )

    override suspend fun stopChatSession(sessionId: String) {
        client.post(
            path = "api/v1/chat/sessions/$sessionId/stop",
            body = null,
            serializer = JsonObject.serializer(),
            scope = "chat",
        )
    }

    override suspend fun renameChatSession(sessionId: String, name: String) {
        client.patch(
            path = "api/v1/chat/sessions/$sessionId",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("display_name", JsonPrimitive(name)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "chat",
        )
    }

    override suspend fun deleteChatSession(sessionId: String) {
        client.delete(
            path = "api/v1/chat/sessions/$sessionId",
            serializer = JsonObject.serializer(),
            scope = "chat",
        )
    }

    override suspend fun chatConfigs(): List<ChatConfig> = client.get(
        path = "api/v1/chat/configs",
        serializer = ChatConfigsPayload.serializer(),
        scope = "chat",
    ).configs

    override suspend fun chatView(viewId: String): ChatViewPayload = client.get(
        path = "api/v1/chat/views/${pathSegment(viewId)}",
        serializer = ChatViewPayload.serializer(),
        scope = "chat",
    )

    override suspend fun workbenchViews(): List<WorkbenchView> = client.get(
        path = "api/v1/chat/workbench/views",
        serializer = ListSerializer(WorkbenchView.serializer()),
        scope = "chat",
    )

    override suspend fun workbenchView(pluginName: String, viewName: String): WorkbenchViewEntry = client.get(
        path = "api/v1/chat/workbench/views/${pathSegment(pluginName)}/${pathSegment(viewName)}",
        serializer = WorkbenchViewEntry.serializer(),
        scope = "chat",
    )

    override suspend fun imBots(): List<String> = client.get(
        path = "api/v1/im/bots",
        serializer = ImBotsPayload.serializer(),
        scope = "im",
    ).botIds

    override suspend fun sendImMessage(umo: String, message: String) {
        client.post(
            path = "api/v1/im/messages",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("umo", JsonPrimitive(umo))
                    put("message", JsonPrimitive(message))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "im",
        )
    }
}
