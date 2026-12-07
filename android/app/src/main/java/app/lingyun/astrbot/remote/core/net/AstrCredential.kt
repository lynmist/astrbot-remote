package app.lingyun.astrbot.remote.core.net

/**
 * 一个连接持有的凭据。两者可以并存，但一次请求只带一种：
 * - API Key 走 `Authorization: Bearer`，覆盖数据面（bot/provider/persona/im/config/chat/data/file/plugin/mcp/skill）。
 * - 管理员会话走 `astrbot_dashboard_jwt` cookie，只用来解锁 system / kb。
 */
sealed interface AstrCredential {

    data class ApiKey(val key: String) : AstrCredential

    data class Session(val jwt: String) : AstrCredential

    /** 登录、setup-status 这类接口不能带旧凭据，否则会干扰服务端判断。 */
    data object None : AstrCredential
}
