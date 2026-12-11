package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface PluginEndpoints {

    suspend fun plugins(): List<PluginSummary>

    suspend fun pluginConfig(pluginId: String): PluginConfigPayload

    /** 必须回传整份 config：服务端只校验通过 schema 的键，漏掉的不会补默认值。 */
    suspend fun savePluginConfig(pluginId: String, config: JsonObject)

    /** 插件 `file` 字段在服务端的文件列表；[key] 是点号连接的配置路径。 */
    suspend fun pluginConfigFiles(pluginId: String, key: String): List<String>

    /** 删除插件 config-files 目录下的一个文件（[path] 是 `files/...` 相对路径）。 */
    suspend fun deletePluginConfigFile(pluginId: String, key: String, path: String)

    suspend fun setPluginEnabled(pluginId: String, enabled: Boolean)

    suspend fun pluginReadme(pluginId: String): String?

    suspend fun pluginChangelog(pluginId: String): String?

    /** 插件视图入口配置：拿到的是带路径令牌的 `content_path`，不是 HTML 本身。 */
    suspend fun pluginView(pluginId: String, viewName: String): PluginViewEntry

    /** 更新只接受 download_url / proxy，没有 reinstall 开关；返回体只有 message。 */
    suspend fun updatePlugin(pluginId: String)

    suspend fun reloadPlugin(pluginId: String)

    suspend fun pluginSources(): PluginSourcesPayload

    /** 新建源只是把对象追加进列表，字段就 url / name 两个。 */
    suspend fun addPluginSource(url: String, name: String?)

    suspend fun deletePluginSource(sourceId: String)

    /** 市场接口直接返回 registry 原始 JSON，筛选只能客户端自己做。 */
    suspend fun marketRaw(): JsonElement

    suspend fun installFromMarket(plugin: MarketPlugin, registryUrl: String? = null)
}

internal class PluginApi(private val client: AstrClient) : PluginEndpoints {

    override suspend fun plugins(): List<PluginSummary> = client.get(
        path = "api/v1/plugins",
        serializer = ListSerializer(PluginSummary.serializer()),
        scope = "plugin",
    )

    override suspend fun pluginConfig(pluginId: String): PluginConfigPayload = client.get(
        path = "api/v1/plugins/$pluginId/config",
        serializer = PluginConfigPayload.serializer(),
        scope = "plugin",
    )

    override suspend fun savePluginConfig(pluginId: String, config: JsonObject) {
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

    override suspend fun pluginConfigFiles(pluginId: String, key: String): List<String> = client.get(
        path = "api/v1/plugins/config-files?plugin_id=${queryParam(pluginId)}&config_key=${queryParam(key)}",
        serializer = PluginConfigFilesPayload.serializer(),
        scope = "plugin",
    ).files

    override suspend fun deletePluginConfigFile(pluginId: String, key: String, path: String) {
        client.delete(
            path = "api/v1/plugins/config-files?plugin_id=${queryParam(pluginId)}&config_key=${queryParam(key)}",
            serializer = JsonObject.serializer(),
            scope = "plugin",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("path", JsonPrimitive(path)) },
            ),
        )
    }

    override suspend fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/plugins/$pluginId/enabled",
            body = AstrClient.json.encodeToString(EnabledPatch.serializer(), EnabledPatch(enabled)),
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }

    override suspend fun pluginReadme(pluginId: String): String? = client.get(
        path = "api/v1/plugins/$pluginId/readme",
        serializer = PluginDocPayload.serializer(),
        scope = "plugin",
    ).content

    override suspend fun pluginChangelog(pluginId: String): String? = client.get(
        path = "api/v1/plugins/$pluginId/changelog",
        serializer = PluginDocPayload.serializer(),
        scope = "plugin",
    ).content

    override suspend fun pluginView(pluginId: String, viewName: String): PluginViewEntry = client.get(
        path = "api/v1/plugins/${pathSegment(pluginId)}/views/${pathSegment(viewName)}",
        serializer = PluginViewEntry.serializer(),
        scope = "plugin",
    )

    override suspend fun updatePlugin(pluginId: String) {
        client.post(
            path = "api/v1/plugins/$pluginId/update",
            body = "{}",
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }

    override suspend fun reloadPlugin(pluginId: String) {
        client.post(
            path = "api/v1/plugins/$pluginId/reload",
            body = null,
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }

    override suspend fun pluginSources(): PluginSourcesPayload = client.get(
        path = "api/v1/plugin-sources",
        serializer = PluginSourcesPayload.serializer(),
        scope = "plugin",
    )

    override suspend fun addPluginSource(url: String, name: String?) {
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

    override suspend fun deletePluginSource(sourceId: String) {
        client.delete(
            path = "api/v1/plugin-sources/$sourceId",
            serializer = JsonObject.serializer(),
            scope = "plugin",
        )
    }

    override suspend fun marketRaw(): JsonElement = client.get(
        path = "api/v1/plugins/market",
        serializer = JsonElement.serializer(),
        scope = "plugin",
    )

    override suspend fun installFromMarket(plugin: MarketPlugin, registryUrl: String?) {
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
