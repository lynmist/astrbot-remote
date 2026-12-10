package app.lingyun.astrbot.remote.core.auth

import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
    val code: String? = null,
    @SerialName("trust_device_flag") val trustDevice: Boolean = true,
)

@Serializable
data class LoginPayload(
    val token: String = "",
    val username: String = "",
    @SerialName("change_pwd_hint") val changePasswordHint: Boolean = false,
    @SerialName("password_upgrade_required") val passwordUpgradeRequired: Boolean = false,
)

@Serializable
data class SetupStatus(
    @SerialName("setup_required") val setupRequired: Boolean = false,
    @SerialName("password_upgrade_required") val passwordUpgradeRequired: Boolean = false,
)

/** 登录成功后的管理员会话：JWT 同时出现在 body 和 cookie 里，cookie 有效期 7 天。 */
data class AdminSession(
    val token: String,
    val cookie: String?,
    val username: String,
    /** 勾选「记住此设备」时服务端下发的 30 天设备令牌，下次登录原样回送可跳过 TOTP。 */
    val trustedDeviceToken: String? = null,
)

/**
 * 只负责登录本身。调用方要用 [AstrCredential.None] 建的 client，
 * 否则旧 Key 会跟着请求一起发出去。
 */
class AuthApi(private val client: AstrClient) {

    suspend fun login(
        username: String,
        password: String,
        code: String? = null,
        trustDevice: Boolean = true,
        trustedDeviceToken: String? = null,
    ): AdminSession {
        val body = AstrClient.json.encodeToString(
            LoginRequest.serializer(),
            LoginRequest(username, password, code, trustDevice),
        )

        val headers = trustedDeviceToken?.takeIf { it.isNotBlank() }
            ?.let { mapOf("Cookie" to "$TRUSTED_DEVICE_COOKIE=$it") }
            ?: emptyMap()

        val response = client.postWithHeaders(
            path = "api/v1/auth/login",
            body = body,
            serializer = LoginPayload.serializer(),
            headers = headers,
        )

        val cookie = response.headers.values("Set-Cookie")
            .firstOrNull { it.startsWith("$JWT_COOKIE=") }
            ?.removePrefix("$JWT_COOKIE=")
            ?.substringBefore(";")

        val trustedToken = response.headers.values("Set-Cookie")
            .firstOrNull { it.startsWith("$TRUSTED_DEVICE_COOKIE=") }
            ?.removePrefix("$TRUSTED_DEVICE_COOKIE=")
            ?.substringBefore(";")

        return AdminSession(
            token = response.data.token,
            cookie = cookie,
            username = response.data.username,
            trustedDeviceToken = trustedToken,
        )
    }

    suspend fun setupStatus(): SetupStatus = client.get(
        path = "api/v1/auth/setup-status",
        serializer = SetupStatus.serializer(),
    )

    companion object {
        const val JWT_COOKIE = AstrClient.JWT_COOKIE

        /** 与服务端 `astrbot/core/utils/totp.py` 的常量保持一致。 */
        const val TRUSTED_DEVICE_COOKIE = "astrbot_totp_trusted_device"
    }
}
