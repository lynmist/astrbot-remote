package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.builtins.ListSerializer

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

    /** 不需要凭据，用来测 RTT，不会因为 Key 无效而失败。 */
    suspend fun startTime(): Long = client.get(
        path = "api/v1/stats/start-time",
        serializer = StartTime.serializer(),
    ).startTime
}
