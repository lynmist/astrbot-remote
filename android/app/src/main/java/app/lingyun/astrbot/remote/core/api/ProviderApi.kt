package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface ProviderEndpoints {

    suspend fun providers(): List<ProviderSummary>

    suspend fun providerSources(): List<ProviderSource>

    /** 来源是整体替换，必须回传原始记录，否则会静默丢掉 unknown 字段。 */
    suspend fun updateProviderSource(sourceId: String, config: JsonObject)

    /** 新建来源 = 往来源列表里 upsert 一条完整配置，`id` 必须自己给。 */
    suspend fun createProviderSource(config: JsonObject)

    suspend fun deleteProviderSource(sourceId: String)

    suspend fun deleteProvider(providerId: String)

    suspend fun setProviderEnabled(providerId: String, enabled: Boolean)

    suspend fun testProvider(providerId: String): ProviderTestResult

    suspend fun sourceModels(sourceId: String): List<String>

    /** 模型条目详情（不合并来源字段），编辑时整份回写，避免把来源的 key 抄进条目。 */
    suspend fun providerConfig(providerId: String): JsonObject

    /** 新建模型条目：body 是 `{config:{…}}`，id 形如 `source/model`。 */
    suspend fun createProvider(config: JsonObject)

    /** 更新模型条目：按旧 id 定位，config 里给新 id 才是改名。 */
    suspend fun updateProvider(providerId: String, config: JsonObject)
}

internal class ProviderApi(private val client: AstrClient) : ProviderEndpoints {

    override suspend fun providers(): List<ProviderSummary> = client.get(
        path = "api/v1/providers",
        serializer = ProvidersPayload.serializer(),
        scope = "provider",
    ).providers

    override suspend fun providerSources(): List<ProviderSource> = ProviderSourceParser.parse(
        client.get(
            path = "api/v1/provider-sources",
            serializer = JsonElement.serializer(),
            scope = "provider",
        ),
    )

    override suspend fun updateProviderSource(sourceId: String, config: JsonObject) {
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

    override suspend fun createProviderSource(config: JsonObject) {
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

    override suspend fun deleteProviderSource(sourceId: String) {
        client.delete(
            path = "api/v1/provider-sources/by-id?source_id=${queryParam(sourceId)}",
            serializer = JsonObject.serializer(),
            scope = "provider",
        )
    }

    override suspend fun deleteProvider(providerId: String) {
        client.delete(
            path = "api/v1/providers/by-id?provider_id=${queryParam(providerId)}",
            serializer = JsonObject.serializer(),
            scope = "provider",
        )
    }

    override suspend fun setProviderEnabled(providerId: String, enabled: Boolean) {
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

    override suspend fun testProvider(providerId: String): ProviderTestResult = client.post(
        path = "api/v1/providers/test",
        body = AstrClient.json.encodeToString(
            ProviderIdRequest.serializer(),
            ProviderIdRequest(providerId),
        ),
        serializer = ProviderTestResult.serializer(),
        scope = "provider",
    )

    override suspend fun sourceModels(sourceId: String): List<String> = client.get(
        path = "api/v1/provider-sources/$sourceId/models",
        serializer = SourceModelsPayload.serializer(),
        scope = "provider",
    ).models

    override suspend fun providerConfig(providerId: String): JsonObject {
        val payload = client.get(
            path = "api/v1/providers/by-id?provider_id=${queryParam(providerId)}",
            serializer = JsonObject.serializer(),
            scope = "provider",
        )
        return payload["provider"] as? JsonObject
            ?: throw AstrException.Decode(IllegalStateException("providers/by-id 缺少 provider"))
    }

    override suspend fun createProvider(config: JsonObject) {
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

    override suspend fun updateProvider(providerId: String, config: JsonObject) {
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
}
