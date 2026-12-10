package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface ConfigEndpoints {

    suspend fun configRoutes(): Map<String, String>

    suspend fun setConfigRoute(umo: String, configId: String)

    suspend fun deleteConfigRoute(umo: String)

    suspend fun systemConfig(): SystemConfigPayload

    /** body 就是整份 config 对象本身，不是 `{config: …}`。 */
    suspend fun saveSystemConfig(config: JsonObject)

    suspend fun configProfiles(): List<ChatConfig>

    suspend fun configProfile(configId: String): ConfigProfilePayload

    suspend fun createConfigProfile(name: String): String

    suspend fun renameConfigProfile(configId: String, name: String)

    suspend fun deleteConfigProfile(configId: String)

    /** 配置档写入同样是整份 config 对象。 */
    suspend fun saveConfigProfile(configId: String, config: JsonObject)
}

internal class ConfigApi(private val client: AstrClient) : ConfigEndpoints {

    override suspend fun configRoutes(): Map<String, String> = client.get(
        path = "api/v1/config-routes",
        serializer = ConfigRoutesPayload.serializer(),
        scope = "config",
    ).routing

    override suspend fun setConfigRoute(umo: String, configId: String) {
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

    override suspend fun deleteConfigRoute(umo: String) {
        client.delete(
            path = "api/v1/config-routes/${pathSegment(umo)}",
            serializer = JsonObject.serializer(),
            scope = "config",
        )
    }

    override suspend fun systemConfig(): SystemConfigPayload = client.get(
        path = "api/v1/system-config",
        serializer = SystemConfigPayload.serializer(),
        scope = "config",
    )

    override suspend fun saveSystemConfig(config: JsonObject) {
        client.put(
            path = "api/v1/system-config",
            body = AstrClient.json.encodeToString(JsonObject.serializer(), config),
            serializer = JsonObject.serializer(),
            scope = "config",
        )
    }

    override suspend fun configProfiles(): List<ChatConfig> = client.get(
        path = "api/v1/config-profiles",
        serializer = ChatConfigsPayload.serializer(),
        scope = "config",
    ).configs

    override suspend fun configProfile(configId: String): ConfigProfilePayload = client.get(
        path = "api/v1/config-profiles/${pathSegment(configId)}",
        serializer = ConfigProfilePayload.serializer(),
        scope = "config",
    )

    override suspend fun createConfigProfile(name: String): String = client.post(
        path = "api/v1/config-profiles",
        body = AstrClient.json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject { put("name", JsonPrimitive(name)) },
        ),
        serializer = ConfigProfileCreated.serializer(),
        scope = "config",
    ).configId

    override suspend fun renameConfigProfile(configId: String, name: String) {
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

    override suspend fun deleteConfigProfile(configId: String) {
        client.delete(
            path = "api/v1/config-profiles/${pathSegment(configId)}",
            serializer = JsonObject.serializer(),
            scope = "config",
        )
    }

    override suspend fun saveConfigProfile(configId: String, config: JsonObject) {
        client.put(
            path = "api/v1/config-profiles/${pathSegment(configId)}",
            body = AstrClient.json.encodeToString(JsonObject.serializer(), config),
            serializer = JsonObject.serializer(),
            scope = "config",
        )
    }
}
