package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET /api/v1/plugins` 数组元素里 App 真正要用的字段；其余字段靠 ignoreUnknownKeys 丢掉。 */@Serializable
data class PluginSummary(
    val name: String = "",
    @SerialName("display_name") val displayName: String? = null,
    val version: String? = null,
    val author: String? = null,
    val desc: String? = null,
    val activated: Boolean = false,
    val failed: Boolean = false,
    val error: String? = null,
    @SerialName("online_version") val onlineVersion: String? = null,
    @SerialName("updates_enabled") val updatesEnabled: Boolean = true,
    val repo: String? = null,
    val pages: List<String> = emptyList(),
    /** metadata 里声明的视图；`pages` 只是旧版的名字数组。 */
    val views: List<PluginViewEntry> = emptyList(),
) {
    val title: String get() = displayName?.takeIf { it.isNotBlank() } ?: name

    /** 装了新版但没更新。 */
    val hasUpdate: Boolean
        get() = !onlineVersion.isNullOrBlank() && onlineVersion != version
}

/** `GET /api/v1/bots/stats`：适配器在线情况，也是 API Key 模式下唯一能验证 Key 的探针。 */
@Serializable
data class BotsStats(
    val platforms: List<PlatformStat> = emptyList(),
    val summary: PlatformSummary = PlatformSummary(),
)

@Serializable
data class PlatformSummary(
    val total: Int = 0,
    val running: Int = 0,
    val error: Int = 0,
    @SerialName("total_errors") val totalErrors: Int = 0,
)

@Serializable
data class PlatformStat(
    val id: String = "",
    val type: String = "",
    @SerialName("display_name") val displayName: String? = null,
    val status: String = "",
    @SerialName("error_count") val errorCount: Int = 0,
)

/** `GET /api/v1/stats/version`：需要 system scope，也就是只有管理员会话能拿到。 */
@Serializable
data class VersionInfo(
    val version: String = "",
    @SerialName("dashboard_version") val dashboardVersion: String? = null,
    @SerialName("password_upgrade_required") val passwordUpgradeRequired: Boolean = false,
)

/** `GET /api/v1/stats/start-time`：这个接口不收凭据，适合纯测延迟。 */
@Serializable
data class StartTime(
    @SerialName("start_time") val startTime: Long = 0,
)

/** `GET /api/v1/stats`：system scope，只有管理员会话拿得到。 */
@Serializable
data class SystemStats(
    @SerialName("message_count") val messageCount: Long = 0,
    val running: Running = Running(),
    @SerialName("start_time") val startTime: Long = 0,
    @SerialName("cpu_percent") val cpuPercent: Double = 0.0,
    val memory: ProcessMemory = ProcessMemory(),
    @SerialName("thread_count") val threadCount: Int = 0,
    @SerialName("platform_count") val platformCount: Int = 0,
    @SerialName("plugin_count") val pluginCount: Int = 0,
    val system: HostSystem? = null,
    @SerialName("daily_usage") val dailyUsage: DailyUsage? = null,
)

@Serializable
data class Running(
    val hours: Int = 0,
    val minutes: Int = 0,
    val seconds: Int = 0,
) {
    val totalSeconds: Long get() = hours * 3600L + minutes * 60L + seconds
}

@Serializable
data class ProcessMemory(
    val process: Long = 0,
    val system: Long = 0,
)

@Serializable
data class HostSystem(
    @SerialName("uptime_seconds") val uptimeSeconds: Long = 0,
    @SerialName("cpu_percent") val cpuPercent: Double = 0.0,
    val memory: HostMemory? = null,
    val disk: DiskUsage? = null,
)

@Serializable
data class HostMemory(
    val used: Long = 0,
    val total: Long = 0,
    val percent: Double = 0.0,
)

@Serializable
data class DiskUsage(
    val used: Long = 0,
    val total: Long = 0,
    val percent: Double = 0.0,
)

@Serializable
data class DailyUsage(
    val today: Usage = Usage(),
    val yesterday: Usage = Usage(),
)

@Serializable
data class Usage(
    val tokens: Long = 0,
    val messages: Long = 0,
    @SerialName("active_sessions") val activeSessions: Int = 0,
)
