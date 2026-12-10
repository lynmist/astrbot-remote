package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface BotEndpoints {

    suspend fun bots(): List<BotConfig>

    suspend fun setBotEnabled(botId: String, enabled: Boolean)

    suspend fun botConfig(botId: String): JsonObject

    /** 适配器配置原样提交，服务端不校验字段，缺 `type` 会 500。 */
    suspend fun createBot(config: JsonObject)

    suspend fun updateBot(botId: String, config: JsonObject)

    /** `cleanup` 是删除时要顺带清掉的关联数据，服务端是重复 query 参数。 */
    suspend fun deleteBot(botId: String, cleanup: List<String> = emptyList())
}

internal class BotApi(private val client: AstrClient) : BotEndpoints {

    override suspend fun bots(): List<BotConfig> = client.get(
        path = "api/v1/bots",
        serializer = BotsPayload.serializer(),
        scope = "bot",
    ).bots

    override suspend fun setBotEnabled(botId: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/bots/$botId/enabled",
            body = AstrClient.json.encodeToString(EnabledPatch.serializer(), EnabledPatch(enabled)),
            serializer = JsonObject.serializer(),
            scope = "bot",
        )
    }

    override suspend fun botConfig(botId: String): JsonObject = client.get(
        path = "api/v1/bots/by-id?bot_id=$botId",
        serializer = BotPayload.serializer(),
        scope = "bot",
    ).bot

    override suspend fun createBot(config: JsonObject) {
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

    override suspend fun updateBot(botId: String, config: JsonObject) {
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

    override suspend fun deleteBot(botId: String, cleanup: List<String>) {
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
}
