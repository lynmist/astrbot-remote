package app.lingyun.astrbot.remote.core.net

/**
 * 连接失败要分得清：地址写错、Key 失效、Key 没权限、服务器拒绝、断网、返回看不懂。
 * 分不清就会像网页版一样，什么错都弹一句“请求失败”。
 */
sealed class AstrException(message: String, cause: Throwable? = null) : Exception(message, cause) {

    /** 用户输入的地址没法变成合法的 base URL。 */
    class InvalidBaseUrl(message: String) : AstrException(message)

    /** 401：没带凭据，或者 Key 被吊销、会话过期。 */
    class Unauthorized(message: String) : AstrException(message)

    /** 403：凭据有效，但这个 token 没有该 scope 的权限。 */
    class Forbidden(message: String, val scope: String?) : AstrException(message)

    /** 其它非 2xx。 */
    class HttpFailure(val code: Int, message: String) : AstrException(message)

    /** 2xx 但 envelope 里 `status=error`：服务器明确拒绝了这次操作。 */
    class ApiError(message: String) : AstrException(message)

    /** DNS、连接被拒、TLS、超时。 */
    class Network(cause: Throwable) : AstrException(cause.message ?: "网络不可达", cause)

    /** 返回体不符合契约。 */
    class Decode(cause: Throwable) : AstrException("返回内容无法解析", cause)

    /** 还没有任何可用连接：不是网络错误，界面上该引导去连接页。 */
    class NoConnection : AstrException(NO_CONNECTION)

    companion object {
        const val NO_CONNECTION = "还没有可用的连接"
    }
}
