package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * M1 只接三个端点：
 * - `bots/stats`（bot scope）验证 API Key 是否可用，顺便拿适配器在线数；
 * - `plugins`（plugin scope）做主冒烟与插件页数据；
 * - `stats/version` + `stats/start-time` 供总览与版本显示，其中 version 需要管理员会话。
 */
class AstrApi(private val client: AstrClient) {

    suspend fun plugins(): List<PluginSummary> = client.get(
        path = "api/v1/plugins",
        serializer = ListSerializer(PluginSummary.serializer()),
        scope = "plugin",
    )

    suspend fun botsStats(): BotsStats = client.get(
        path = "api/v1/bots/stats",
        serializer = BotsStats.serializer(),
        scope = "bot",
    )

    suspend fun version(): VersionInfo = client.get(
        path = "api/v1/stats/version",
        serializer = VersionInfo.serializer(),
        scope = "system",
    )

    suspend fun startTime(): Long = client.get(
        path = "api/v1/stats/start-time",
        serializer = StartTime.serializer(),
    ).startTime

    /** 总览页要的那一大坨：CPU、内存、线程、消息数、在线适配器。 */
    suspend fun stats(): SystemStats = client.get(
        path = "api/v1/stats",
        serializer = SystemStats.serializer(),
        scope = "system",
    )

    suspend fun bots(): List<BotConfig> = client.get(
        path = "api/v1/bots",
        serializer = BotsPayload.serializer(),
        scope = "bot",
    ).bots

    suspend fun botTypes(): List<BotType> = client.get(
        path = "api/v1/bot-types",
        serializer = BotTypesPayload.serializer(),
        scope = "bot",
    ).botTypes

    suspend fun setBotEnabled(botId: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/bots/$botId/enabled",
            body = AstrClient.json.encodeToString(EnabledPatch.serializer(), EnabledPatch(enabled)),
            serializer = JsonObject.serializer(),
            scope = "bot",
        )
    }

    suspend fun botConfig(botId: String): JsonObject = client.get(
        path = "api/v1/bots/by-id?bot_id=$botId",
        serializer = BotPayload.serializer(),
        scope = "bot",
    ).bot

    /** 适配器配置原样提交，服务端不校验字段，缺 `type` 会 500。 */
    suspend fun createBot(config: JsonObject) {
        client.post(
            path = "api/v1/bots",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("config", config) },
            ),
            serializer = JsonObject.serializer(),
            scope = "bot",
        )
    }

    suspend fun updateBot(botId: String, config: JsonObject) {
        client.put(
            path = "api/v1/bots/by-id",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("bot_id", JsonPrimitive(botId))
                    put("config", config)
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "bot",
        )
    }

    suspend fun deleteBot(botId: String) {
        client.delete(
            path = "api/v1/bots/$botId",
            serializer = JsonObject.serializer(),
            scope = "bot",
        )
    }

    suspend fun providers(): List<ProviderSummary> = client.get(
        path = "api/v1/providers",
        serializer = ProvidersPayload.serializer(),
        scope = "provider",
    ).providers

    suspend fun providerSources(): List<ProviderSource> = ProviderSourceParser.parse(
        client.get(
            path = "api/v1/provider-sources",
            serializer = JsonElement.serializer(),
            scope = "provider",
        ),
    )

    /** 来源是整体替换，必须回传原始记录，否则会静默丢掉 unknown 字段。 */
    suspend fun updateProviderSource(sourceId: String, config: JsonObject) {
        client.put(
            path = "api/v1/provider-sources/$sourceId",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("config", config) },
            ),
            serializer = JsonObject.serializer(),
            scope = "provider",
        )
    }

    suspend fun setProviderEnabled(providerId: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/providers/enabled",
            body = AstrClient.json.encodeToString(
                ProviderEnabledRequest.serializer(),
                ProviderEnabledRequest(providerId, enabled),
            ),
            serializer = JsonObject.serializer(),
            scope = "provider",
        )
    }

    suspend fun testProvider(providerId: String): ProviderTestResult = client.post(
        path = "api/v1/providers/test",
        body = AstrClient.json.encodeToString(
            ProviderIdRequest.serializer(),
            ProviderIdRequest(providerId),
        ),
        serializer = ProviderTestResult.serializer(),
        scope = "provider",
    )

    suspend fun sourceModels(sourceId: String): List<String> = client.get(
        path = "api/v1/provider-sources/$sourceId/models",
        serializer = SourceModelsPayload.serializer(),
        scope = "provider",
    ).models

    suspend fun pluginConfig(pluginId: String): PluginConfigPayload = client.get(
        path = "api/v1/plugins/$pluginId/config",
        serializer = PluginConfigPayload.serializer(),
        scope = "plugin",
    )

    /** 必须回传整份 config：服务端只校验通过 schema 的键，漏掉的不会补默认值。 */
    suspend fun savePluginConfig(pluginId: String, config: JsonObject) {
        client.put(
            path = "api/v1/plugins/$pluginId/config",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("config", config) },
            ),
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }

    suspend fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/plugins/$pluginId/enabled",
            body = AstrClient.json.encodeToString(EnabledPatch.serializer(), EnabledPatch(enabled)),
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }

    suspend fun pluginReadme(pluginId: String): String? = client.get(
        path = "api/v1/plugins/$pluginId/readme",
        serializer = PluginDocPayload.serializer(),
        scope = "plugin",
    ).content

    suspend fun pluginChangelog(pluginId: String): String? = client.get(
        path = "api/v1/plugins/$pluginId/changelog",
        serializer = PluginDocPayload.serializer(),
        scope = "plugin",
    ).content

    /** 更新只接受 download_url / proxy，没有 reinstall 开关；返回体只有 message。 */
    suspend fun updatePlugin(pluginId: String) {
        client.post(
            path = "api/v1/plugins/$pluginId/update",
            body = "{}",
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }

    suspend fun reloadPlugin(pluginId: String) {
        client.post(
            path = "api/v1/plugins/$pluginId/reload",
            body = null,
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }

    suspend fun pluginSources(): PluginSourcesPayload = client.get(
        path = "api/v1/plugin-sources",
        serializer = PluginSourcesPayload.serializer(),
        scope = "plugin",
    )

    /** 新建源只是把对象追加进列表，字段就 url / name 两个。 */
    suspend fun addPluginSource(url: String, name: String?) {
        client.post(
            path = "api/v1/plugin-sources",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("url", JsonPrimitive(url))
                    if (!name.isNullOrBlank()) put("name", JsonPrimitive(name))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }

    suspend fun deletePluginSource(sourceId: String) {
        client.delete(
            path = "api/v1/plugin-sources/$sourceId",
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }

    suspend fun personas(): List<Persona> = client.get(
        path = "api/v1/personas",
        serializer = ListSerializer(Persona.serializer()),
        scope = "persona",
    )

    suspend fun updatePersona(personaId: String, prompt: String) {
        client.put(
            path = "api/v1/personas/by-id",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("persona_id", JsonPrimitive(personaId))
                    put("system_prompt", JsonPrimitive(prompt))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    /** skills 的返回结构在版本间有出入，先按原始 JSON 取，屏幕层再做兜底。 */
    suspend fun skillsRaw(): JsonElement = client.get(
        path = "api/v1/skills",
        serializer = JsonElement.serializer(),
        scope = "skill",
    )

    /** MCP 挂在 tools.py 下，返回结构同样按原始 JSON 取。 */
    suspend fun mcpServersRaw(): JsonElement = client.get(
        path = "api/v1/mcp/servers",
        serializer = JsonElement.serializer(),
        scope = "mcp",
    )

    suspend fun setMcpEnabled(serverName: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/mcp/servers/$serverName/enabled",
            body = AstrClient.json.encodeToString(EnabledPatch.serializer(), EnabledPatch(enabled)),
            serializer = JsonObject.serializer(),
            scope = "mcp",
        )
    }

    suspend fun createPersona(personaId: String, prompt: String) {
        client.post(
            path = "api/v1/personas",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("persona_id", JsonPrimitive(personaId))
                    put("system_prompt", JsonPrimitive(prompt))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    suspend fun deletePersona(personaId: String) {
        client.delete(
            path = "api/v1/personas/$personaId",
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    suspend fun chatSessions(): ChatSessionsPage = client.get(
        path = "api/v1/chat/sessions?page=1&page_size=50",
        serializer = ChatSessionsPage.serializer(),
        scope = "chat",
    )

    suspend fun chatSession(sessionId: String): ChatSessionDetail = client.get(
        path = "api/v1/chat/sessions/$sessionId?page=1&page_size=200",
        serializer = ChatSessionDetail.serializer(),
        scope = "chat",
    )

    /** 停止只发一次请求；流不会立刻关，服务端会让 run 自己发 end。 */
    suspend fun stopChatSession(sessionId: String) {
        client.post(
            path = "api/v1/chat/sessions/$sessionId/stop",
            body = null,
            serializer = JsonObject.serializer(),
            scope = "chat",
        )
    }

    suspend fun renameChatSession(sessionId: String, name: String) {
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

    suspend fun deleteChatSession(sessionId: String) {
        client.delete(
            path = "api/v1/chat/sessions/$sessionId",
            serializer = JsonObject.serializer(),
            scope = "chat",
        )
    }

    /** 配置档列表；`id = "default"` 表示服务端当前配置，发消息时不必带 config_id。 */
    suspend fun chatConfigs(): List<ChatConfig> = client.get(
        path = "api/v1/chat/configs",
        serializer = ChatConfigsPayload.serializer(),
        scope = "chat",
    ).configs

    /** 已配置的平台适配器 id；离线也算，真正发送时服务端才校验是否在跑。 */
    suspend fun imBots(): List<String> = client.get(
        path = "api/v1/im/bots",
        serializer = ImBotsPayload.serializer(),
        scope = "im",
    ).botIds

    /** 只发纯文本，`umo` 形如 `qq-main:GroupMessage:123456`。 */
    suspend fun sendImMessage(umo: String, message: String) {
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

    /** 市场接口直接返回 registry 原始 JSON，筛选只能客户端自己做。 */
    suspend fun marketRaw(): JsonElement = client.get(
        path = "api/v1/plugins/market",
        serializer = JsonElement.serializer(),
        scope = "plugin",
    )

    suspend fun installFromMarket(plugin: MarketPlugin, registryUrl: String? = null) {
        val body = buildJsonObject {
            put("url", JsonPrimitive(plugin.repo.orEmpty()))
            put("market_plugin_id", JsonPrimitive(plugin.pluginId))
            if (!registryUrl.isNullOrBlank()) put("registry_url", JsonPrimitive(registryUrl))
            if (!plugin.downloadUrl.isNullOrBlank()) put("download_url", JsonPrimitive(plugin.downloadUrl))
        }
        client.post(
            path = "api/v1/plugins/install/git",
            body = AstrClient.json.encodeToString(JsonObject.serializer(), body),
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }
}
