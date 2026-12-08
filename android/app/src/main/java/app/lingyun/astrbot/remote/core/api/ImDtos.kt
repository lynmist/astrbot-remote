package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * IM 推送：`GET /im/bots` 只回平台 id（`open_api_service.py:get_bots`），
 * `POST /im/messages` 收 `{umo, message}`，message 可以是字符串，服务端会自己包成 plain part。
 */
@Serializable
data class ImBotsPayload(
    @SerialName("bot_ids") val botIds: List<String> = emptyList(),
)

/** umo 的格式是 `platform_id:message_type:session_id`（`message_session.py:from_str`）。 */
object ImUmo {
    const val GROUP = "GroupMessage"
    const val FRIEND = "FriendMessage"
    const val OTHER = "OtherMessage"

    fun of(platformId: String, type: String, sessionId: String): String =
        "${platformId.trim()}:$type:${sessionId.trim()}"
}
