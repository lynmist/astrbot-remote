package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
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

    /** `cleanup` 是删除时要顺带清掉的关联数据，服务端是重复 query 参数。 */
    suspend fun deleteBot(botId: String, cleanup: List<String> = emptyList()) {
        val query = if (cleanup.isEmpty()) {
            ""
        } else {
            cleanup.joinToString("&") { "cleanup=$it" }.let { "?$it" }
        }
        client.delete(
            path = "api/v1/bots/$botId$query",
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

    /** 新建来源 = 往来源列表里 upsert 一条完整配置，`id` 必须自己给。 */
    suspend fun createProviderSource(config: JsonObject) {
        client.post(
            path = "api/v1/provider-sources",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("config", config) },
            ),
            serializer = JsonObject.serializer(),
            scope = "provider",
        )
    }

    suspend fun deleteProviderSource(sourceId: String) {
        val encoded = java.net.URLEncoder.encode(sourceId, "UTF-8")
        client.delete(
            path = "api/v1/provider-sources/by-id?source_id=$encoded",
            serializer = JsonObject.serializer(),
            scope = "provider",
        )
    }

    suspend fun deleteProvider(providerId: String) {
        client.delete(
            path = "api/v1/providers/by-id?provider_id=${queryParam(providerId)}",
            serializer = JsonObject.serializer(),
            scope = "provider",
        )
    }

    /** 模型条目详情（不合并来源字段），编辑时整份回写，避免把来源的 key 抄进条目。 */
    suspend fun providerConfig(providerId: String): JsonObject {
        val payload = client.get(
            path = "api/v1/providers/by-id?provider_id=${queryParam(providerId)}",
            serializer = JsonObject.serializer(),
            scope = "provider",
        )
        return payload["provider"] as? JsonObject
            ?: throw AstrException.Decode(IllegalStateException("providers/by-id 缺少 provider"))
    }

    /** 新建模型条目：body 是 `{config:{…}}`，id 形如 `source/model`。 */
    suspend fun createProvider(config: JsonObject) {
        client.post(
            path = "api/v1/providers",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("config", config) },
            ),
            serializer = JsonObject.serializer(),
            scope = "provider",
        )
    }

    /** 更新模型条目：按旧 id 定位，config 里给新 id 才是改名。 */
    suspend fun updateProvider(providerId: String, config: JsonObject) {
        client.put(
            path = "api/v1/providers/by-id",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("provider_id", JsonPrimitive(providerId))
                    put("config", config)
                },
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

    /** 新建：`active` 和服务器字段平铺在 body 里，服务端会原样存进 `mcpServers[name]`。 */
    suspend fun createMcpServer(name: String, fields: JsonObject, active: Boolean) {
        client.post(
            path = "api/v1/mcp/servers",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("name", JsonPrimitive(name))
                    put("active", JsonPrimitive(active))
                    fields.forEach { (key, value) -> put(key, value) }
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "mcp",
        )
    }

    /** 更新按旧名定位，`oldName` 和 `name` 不同就是改名。 */
    suspend fun updateMcpServer(oldName: String, name: String, fields: JsonObject, active: Boolean) {
        client.put(
            path = "api/v1/mcp/servers/by-name",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("server_name", JsonPrimitive(oldName))
                    put("name", JsonPrimitive(name))
                    put("oldName", JsonPrimitive(oldName))
                    put("active", JsonPrimitive(active))
                    fields.forEach { (key, value) -> put(key, value) }
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "mcp",
        )
    }

    suspend fun deleteMcpServer(serverName: String) {
        val encoded = java.net.URLEncoder.encode(serverName, "UTF-8")
        client.delete(
            path = "api/v1/mcp/servers/by-name?server_name=$encoded",
            serializer = JsonObject.serializer(),
            scope = "mcp",
        )
    }

    /** 只传服务器名，服务端会拿已存的配置去连一次；成功时 data 是工具列表。 */
    suspend fun testMcpServer(serverName: String): JsonElement = client.post(
        path = "api/v1/mcp/servers/test",
        body = AstrClient.json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject { put("server_name", JsonPrimitive(serverName)) },
        ),
        serializer = JsonElement.serializer(),
        scope = "mcp",
    )

    /** Skills 的启停走 `PATCH /skills/by-name`，`enabled` 是 `active` 的别名。 */
    suspend fun setSkillEnabled(skillName: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/skills/by-name",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("skill_name", JsonPrimitive(skillName))
                    put("enabled", JsonPrimitive(enabled))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "skill",
        )
    }

    suspend fun deleteSkill(skillName: String) {
        client.delete(
            path = "api/v1/skills/by-name?skill_name=${queryParam(skillName)}",
            serializer = JsonObject.serializer(),
            scope = "skill",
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

    suspend fun personaFolders(): List<PersonaFolder> = client.get(
        path = "api/v1/persona-folders",
        serializer = ListSerializer(PersonaFolder.serializer()),
        scope = "persona",
    )

    /** 完整文件夹树：只有这个接口能拿到子文件夹。 */
    suspend fun personaFolderTree(): List<PersonaFolder> = client.get(
        path = "api/v1/personas/tree",
        serializer = ListSerializer(PersonaFolder.serializer()),
        scope = "persona",
    )

    /** 拖拽/上下移最后都走这里：一次提交完整的 sort_order 列表。 */
    suspend fun reorderPersonas(items: List<PersonaSortItem>) {
        client.post(
            path = "api/v1/personas/reorder",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put(
                        "items",
                        buildJsonArray {
                            items.forEach { item ->
                                add(
                                    buildJsonObject {
                                        put("id", JsonPrimitive(item.id))
                                        put("type", JsonPrimitive(item.type))
                                        put("sort_order", JsonPrimitive(item.sortOrder))
                                    },
                                )
                            }
                        },
                    )
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    /** `folder_id` 传 null 表示移回未分组。 */
    suspend fun movePersona(personaId: String, folderId: String?) {
        client.post(
            path = "api/v1/personas/move",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("persona_id", JsonPrimitive(personaId))
                    put("folder_id", folderId?.let { JsonPrimitive(it) } ?: JsonNull)
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    suspend fun createPersonaFolder(name: String, parentId: String? = null) {
        client.post(
            path = "api/v1/persona-folders",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("name", JsonPrimitive(name))
                    parentId?.takeIf { it.isNotBlank() }?.let { put("parent_id", JsonPrimitive(it)) }
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    suspend fun deletePersonaFolder(folderId: String) {
        client.delete(
            path = "api/v1/persona-folders/$folderId",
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

    // ---- M5：日志、定时任务、API Key（都是 system scope，API Key 拿不到） ----

    suspend fun logHistory(): List<LogEntry> = client.get(
        path = "api/v1/logs/history",
        serializer = LogHistoryPayload.serializer(),
        scope = "system",
    ).logs

    suspend fun traceSettings(): Boolean = client.get(
        path = "api/v1/trace/settings",
        serializer = TraceSettings.serializer(),
        scope = "system",
    ).traceEnable

    suspend fun setTraceEnabled(enabled: Boolean) {
        client.put(
            path = "api/v1/trace/settings",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("trace_enable", JsonPrimitive(enabled)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    suspend fun traces(query: String = "", errors: Boolean = false): TraceListPayload {
        val params = buildString {
            append("limit=50&page=1")
            if (errors) append("&errors=true")
            query.trim().takeIf { it.isNotEmpty() }?.let { append("&query=").append(queryParam(it)) }
        }
        return client.get(
            path = "api/v1/trace/history?$params",
            serializer = TraceListPayload.serializer(),
            scope = "system",
        )
    }

    suspend fun traceDetail(traceId: String): JsonObject = client.get(
        path = "api/v1/trace/${pathSegment(traceId)}",
        serializer = JsonObject.serializer(),
        scope = "system",
    )

    suspend fun configRoutes(): Map<String, String> = client.get(
        path = "api/v1/config-routes",
        serializer = ConfigRoutesPayload.serializer(),
        scope = "config",
    ).routing

    suspend fun setConfigRoute(umo: String, configId: String) {
        client.put(
            path = "api/v1/config-routes/${pathSegment(umo)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("config_id", JsonPrimitive(configId)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "config",
        )
    }

    suspend fun deleteConfigRoute(umo: String) {
        client.delete(
            path = "api/v1/config-routes/${pathSegment(umo)}",
            serializer = JsonObject.serializer(),
            scope = "config",
        )
    }

    /** 只用来探测 `file` scope：随便取一个不存在的附件 id，403 才是没权限。 */
    suspend fun fileScopeProbe() {
        client.get(
            path = "api/v1/files/__probe__",
            serializer = JsonObject.serializer(),
            scope = "file",
        )
    }

    // ---- M5：会话规则与分组（data scope） ----

    /** 插件配置 `_special: umo` 的候选：最近活跃的会话。 */
    suspend fun activeUmos(): ActiveUmosPayload = client.get(
        path = "api/v1/sessions/active-umos",
        serializer = ActiveUmosPayload.serializer(),
        scope = "data",
    )

    /** 插件配置 `_special: sender_id` 的候选，先取最近 50 条。 */
    suspend fun sessionSenders(limit: Int = 50): List<SessionSender> = client.get(
        path = "api/v1/sessions/senders?limit=$limit&page=1",
        serializer = SessionSendersPayload.serializer(),
        scope = "data",
    ).senders

    suspend fun sessionRules(page: Int = 1, pageSize: Int = 50, search: String? = null): SessionRulesPayload {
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

    /** `rule_key` 省略时只清覆盖；`config_binding` 会连配置档绑定一起清掉。 */
    suspend fun deleteSessionRule(umo: String, ruleKey: String?) {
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

    suspend fun sessionGroups(): List<SessionGroup> = client.get(
        path = "api/v1/session-groups",
        serializer = SessionGroupsPayload.serializer(),
        scope = "data",
    ).groups

    suspend fun createSessionGroup(name: String) {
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

    suspend fun deleteSessionGroup(groupId: String) {
        client.delete(
            path = "api/v1/session-groups/${pathSegment(groupId)}",
            serializer = JsonObject.serializer(),
            scope = "data",
        )
    }

    // ---- M5：知识库（kb scope，API Key 默认没有，必须管理员会话） ----

    suspend fun knowledgeBases(page: Int = 1, pageSize: Int = 50): KnowledgeListPayload = client.get(
        path = "api/v1/knowledge-bases?page=$page&page_size=$pageSize",
        serializer = KnowledgeListPayload.serializer(),
        scope = "kb",
    )

    /** 创建只关心是否成功，返回结构各版本有出入，按原始 JSON 收。 */
    suspend fun createKnowledgeBase(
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

    suspend fun deleteKnowledgeBase(kbId: String) {
        client.delete(
            path = "api/v1/knowledge-bases/${pathSegment(kbId)}",
            serializer = JsonObject.serializer(),
            scope = "kb",
        )
    }

    suspend fun knowledgeDocuments(
        kbId: String,
        page: Int = 1,
        pageSize: Int = 100,
    ): KnowledgeDocumentsPayload = client.get(
        path = "api/v1/knowledge-bases/${pathSegment(kbId)}/documents?page=$page&page_size=$pageSize",
        serializer = KnowledgeDocumentsPayload.serializer(),
        scope = "kb",
    )

    suspend fun deleteKnowledgeDocument(kbId: String, docId: String) {
        client.delete(
            path = "api/v1/knowledge-bases/${pathSegment(kbId)}/documents/${pathSegment(docId)}",
            serializer = JsonObject.serializer(),
            scope = "kb",
        )
    }

    suspend fun cronJobs(): List<CronJob> = client.get(
        path = "api/v1/cron/jobs",
        serializer = ListSerializer(CronJob.serializer()),
        scope = "system",
    )

    /** body 是自由结构：`{name, cron_expression, session, note, enabled}`，服务端再翻成 payload。 */
    suspend fun createCronJob(payload: JsonObject) {
        client.post(
            path = "api/v1/cron/jobs",
            body = AstrClient.json.encodeToString(JsonObject.serializer(), payload),
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    /** 局部更新：只传 `{enabled}` 也能用，服务端会保留其它字段。 */
    suspend fun updateCronJob(jobId: String, payload: JsonObject) {
        client.patch(
            path = "api/v1/cron/jobs/$jobId",
            body = AstrClient.json.encodeToString(JsonObject.serializer(), payload),
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    suspend fun deleteCronJob(jobId: String) {
        client.delete(
            path = "api/v1/cron/jobs/$jobId",
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    suspend fun runCronJob(jobId: String) {
        client.post(
            path = "api/v1/cron/jobs/$jobId/run",
            body = null,
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    suspend fun apiKeys(): List<ApiKey> = client.get(
        path = "api/v1/api-keys",
        serializer = ListSerializer(ApiKey.serializer()),
        scope = "system",
    )

    /** 返回体带一次性的 `api_key` 明文，界面必须提示只显示一次。 */
    suspend fun createApiKey(payload: JsonObject): ApiKey = client.post(
        path = "api/v1/api-keys",
        body = AstrClient.json.encodeToString(JsonObject.serializer(), payload),
        serializer = ApiKey.serializer(),
        scope = "system",
    )

    suspend fun revokeApiKey(keyId: String) {
        client.post(
            path = "api/v1/api-keys/$keyId/revoke",
            body = null,
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    suspend fun deleteApiKey(keyId: String) {
        client.delete(
            path = "api/v1/api-keys/$keyId",
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    // ---- M5：备份（system scope，下载走 token 而不是凭据头） ----

    suspend fun backups(page: Int = 1, pageSize: Int = 50): BackupListPayload = client.get(
        path = "api/v1/backups?page=$page&page_size=$pageSize",
        serializer = BackupListPayload.serializer(),
        scope = "system",
    )

    /** 导出是后台任务：只回 task_id，进度用 [backupTask] 轮询。 */
    suspend fun createBackup(): String = client.post(
        path = "api/v1/backups",
        body = null,
        serializer = BackupTaskCreated.serializer(),
        scope = "system",
    ).taskId

    suspend fun backupTask(taskId: String): BackupTask = client.get(
        path = "api/v1/backups/tasks/$taskId",
        serializer = BackupTask.serializer(),
        scope = "system",
    )

    suspend fun checkBackup(filename: String): BackupPrecheck = client.post(
        path = "api/v1/backups/${pathSegment(filename)}/check",
        body = null,
        serializer = BackupPrecheck.serializer(),
        scope = "system",
    )

    /** 必须显式 confirmed，否则服务端直接拒绝；导入会清空并覆盖现有数据。 */
    suspend fun importBackup(filename: String): String = client.post(
        path = "api/v1/backups/${pathSegment(filename)}/import",
        body = AstrClient.json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject { put("confirmed", JsonPrimitive(true)) },
        ),
        serializer = BackupTaskCreated.serializer(),
        scope = "system",
    ).taskId

    suspend fun renameBackup(filename: String, newName: String) {
        client.patch(
            path = "api/v1/backups/${pathSegment(filename)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("new_name", JsonPrimitive(newName)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    suspend fun deleteBackup(filename: String) {
        client.delete(
            path = "api/v1/backups/${pathSegment(filename)}",
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    // ---- M5：对话记录（data scope，列表默认不带 history） ----

    suspend fun conversations(
        page: Int = 1,
        pageSize: Int = 20,
        platform: String? = null,
        keyword: String? = null,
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

    suspend fun conversationFilterOptions(): List<ConversationBot> = client.get(
        path = "api/v1/conversations/filter-options",
        serializer = ConversationFilterOptions.serializer(),
        scope = "data",
    ).bots

    suspend fun conversationDetail(cid: String, userId: String): ConversationDetail = client.get(
        path = "api/v1/conversations/${pathSegment(cid)}?user_id=${queryParam(userId)}",
        serializer = ConversationDetail.serializer(),
        scope = "data",
    )

    suspend fun renameConversation(cid: String, userId: String, title: String) {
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

    suspend fun deleteConversation(cid: String, userId: String) {
        client.delete(
            path = "api/v1/conversations/${pathSegment(cid)}?user_id=${queryParam(userId)}",
            serializer = JsonObject.serializer(),
            scope = "data",
        )
    }

    // ---- M5：系统配置与配置档（config scope；写入时整份 JSON 回传） ----

    suspend fun systemConfig(): SystemConfigPayload = client.get(
        path = "api/v1/system-config",
        serializer = SystemConfigPayload.serializer(),
        scope = "config",
    )

    /** body 就是整份 config 对象本身，不是 `{config: …}`。 */
    suspend fun saveSystemConfig(config: JsonObject) {
        client.put(
            path = "api/v1/system-config",
            body = AstrClient.json.encodeToString(JsonObject.serializer(), config),
            serializer = JsonObject.serializer(),
            scope = "config",
        )
    }

    suspend fun configProfiles(): List<ChatConfig> = client.get(
        path = "api/v1/config-profiles",
        serializer = ChatConfigsPayload.serializer(),
        scope = "config",
    ).configs

    suspend fun configProfile(configId: String): ConfigProfilePayload = client.get(
        path = "api/v1/config-profiles/${pathSegment(configId)}",
        serializer = ConfigProfilePayload.serializer(),
        scope = "config",
    )

    suspend fun createConfigProfile(name: String): String = client.post(
        path = "api/v1/config-profiles",
        body = AstrClient.json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject { put("name", JsonPrimitive(name)) },
        ),
        serializer = ConfigProfileCreated.serializer(),
        scope = "config",
    ).configId

    suspend fun renameConfigProfile(configId: String, name: String) {
        client.patch(
            path = "api/v1/config-profiles/${pathSegment(configId)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("name", JsonPrimitive(name)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "config",
        )
    }

    suspend fun deleteConfigProfile(configId: String) {
        client.delete(
            path = "api/v1/config-profiles/${pathSegment(configId)}",
            serializer = JsonObject.serializer(),
            scope = "config",
        )
    }

    /** 配置档写入同样是整份 config 对象。 */
    suspend fun saveConfigProfile(configId: String, config: JsonObject) {
        client.put(
            path = "api/v1/config-profiles/${pathSegment(configId)}",
            body = AstrClient.json.encodeToString(JsonObject.serializer(), config),
            serializer = JsonObject.serializer(),
            scope = "config",
        )
    }

    // ---- M5：命令管理（tool scope，API Key 默认没有，一般要管理员会话） ----

    suspend fun commands(): CommandListPayload = client.get(
        path = "api/v1/commands",
        serializer = CommandListPayload.serializer(),
        scope = "tool",
    )

    /** 服务端 PATCH 一次只处理一个分支：enabled / alias / permission_group。 */
    suspend fun setCommandEnabled(handler: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/commands/${pathSegment(handler)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("enabled", JsonPrimitive(enabled)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "tool",
        )
    }

    suspend fun renameCommand(handler: String, alias: String, aliases: List<String>) {
        client.patch(
            path = "api/v1/commands/${pathSegment(handler)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("alias", JsonPrimitive(alias))
                    put("aliases", buildJsonArray { aliases.forEach { add(JsonPrimitive(it)) } })
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "tool",
        )
    }

    suspend fun setCommandPermission(handler: String, permission: String) {
        client.patch(
            path = "api/v1/commands/${pathSegment(handler)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("permission_group", JsonPrimitive(permission)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "tool",
        )
    }
}

/** 备份文件名进 URL path，空格和中文都要编码。 */
internal fun pathSegment(value: String): String =
    java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

/** query 参数里的 umo 带 `!` 和 `:`，统一按 UTF-8 编码。 */
internal fun queryParam(value: String): String =
    java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
