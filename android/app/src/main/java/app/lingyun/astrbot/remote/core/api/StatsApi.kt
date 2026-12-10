package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient

interface StatsEndpoints {

    suspend fun version(): VersionInfo

    suspend fun startTime(): Long

    /** 总览页要的那一大坨：CPU、内存、线程、消息数、在线适配器。 */
    suspend fun stats(): SystemStats

    suspend fun botsStats(): BotsStats

    suspend fun botTypes(): List<BotType>
}

internal class StatsApi(private val client: AstrClient) : StatsEndpoints {

    override suspend fun version(): VersionInfo = client.get(
        path = "api/v1/stats/version",
        serializer = VersionInfo.serializer(),
        scope = "system",
    )

    override suspend fun startTime(): Long = client.get(
        path = "api/v1/stats/start-time",
        serializer = StartTime.serializer(),
    ).startTime

    override suspend fun stats(): SystemStats = client.get(
        path = "api/v1/stats",
        serializer = SystemStats.serializer(),
        scope = "system",
    )

    override suspend fun botsStats(): BotsStats = client.get(
        path = "api/v1/bots/stats",
        serializer = BotsStats.serializer(),
        scope = "bot",
    )

    override suspend fun botTypes(): List<BotType> = client.get(
        path = "api/v1/bot-types",
        serializer = BotTypesPayload.serializer(),
        scope = "bot",
    ).botTypes
}
