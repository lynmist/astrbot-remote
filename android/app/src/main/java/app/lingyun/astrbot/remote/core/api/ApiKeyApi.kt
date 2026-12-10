package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject

interface ApiKeyEndpoints {

    suspend fun apiKeys(): List<ApiKey>

    /** 返回体带一次性的 `api_key` 明文，界面必须提示只显示一次。 */
    suspend fun createApiKey(payload: JsonObject): ApiKey

    suspend fun revokeApiKey(keyId: String)

    suspend fun deleteApiKey(keyId: String)
}

internal class ApiKeyApi(private val client: AstrClient) : ApiKeyEndpoints {

    override suspend fun apiKeys(): List<ApiKey> = client.get(
        path = "api/v1/api-keys",
        serializer = ListSerializer(ApiKey.serializer()),
        scope = "system",
    )

    override suspend fun createApiKey(payload: JsonObject): ApiKey = client.post(
        path = "api/v1/api-keys",
        body = AstrClient.json.encodeToString(JsonObject.serializer(), payload),
        serializer = ApiKey.serializer(),
        scope = "system",
    )

    override suspend fun revokeApiKey(keyId: String) {
        client.post(
            path = "api/v1/api-keys/$keyId/revoke",
            body = null,
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    override suspend fun deleteApiKey(keyId: String) {
        client.delete(
            path = "api/v1/api-keys/$keyId",
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }
}
