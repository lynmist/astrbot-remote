package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `GET /commands` → `{items, summary, wake_prefix}`。`items` 按指令名排序，
 * 指令组带 `sub_commands`；`handler_full_name` 是更新时的主键。
 */
@Serializable
data class CommandListPayload(
    val items: List<CommandItem> = emptyList(),
    val summary: CommandSummary = CommandSummary(),
    @SerialName("wake_prefix") val wakePrefix: List<String> = emptyList(),
)

@Serializable
data class CommandSummary(
    val total: Int = 0,
    val disabled: Int = 0,
    val conflicts: Int = 0,
)

@Serializable
data class CommandItem(
    @SerialName("handler_full_name") val handler: String = "",
    @SerialName("handler_name") val handlerName: String = "",
    val plugin: String = "",
    @SerialName("plugin_display_name") val pluginDisplayName: String? = null,
    val description: String = "",
    val type: String = "",
    @SerialName("effective_command") val command: String = "",
    val aliases: List<String> = emptyList(),
    val permission: String = "",
    val enabled: Boolean = true,
    @SerialName("plugin_activated") val pluginActivated: Boolean = true,
    @SerialName("is_group") val isGroup: Boolean = false,
    @SerialName("has_conflict") val hasConflict: Boolean = false,
    @SerialName("reserved") val reserved: Boolean = false,
    @SerialName("sub_commands") val subCommands: List<CommandItem> = emptyList(),
) {
    val title: String get() = command.ifBlank { handlerName.ifBlank { handler } }

    val subtitle: String
        get() {
            val parts = mutableListOf<String>()
            if (isGroup && subCommands.isNotEmpty()) parts += "${subCommands.size} 个子指令"
            parts += pluginDisplayName?.takeIf { it.isNotBlank() } ?: plugin.ifBlank { "未知插件" }
            return parts.joinToString(" · ")
        }
}
