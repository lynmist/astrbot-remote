package app.lingyun.astrbot.remote.core.conn

import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.profile.Profile
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import kotlinx.coroutines.flow.first
import okhttp3.HttpUrl
import okhttp3.OkHttpClient

/** 当前连接解析出的全部出口：页面不再各自拼 AstrClient / baseUrl / headers。 */
data class AstrSession(
    val profile: Profile,
    val api: AstrApi,
    val baseUrl: HttpUrl,
    val headers: Map<String, String>,
    val http: OkHttpClient,
)

/** 当前连接 → 可直接用的 [AstrApi]。每个页面都用它，避免各自拼装凭据。 */
object ActiveConnection {

    suspend fun profile(store: ProfileStore): Profile? {
        val profiles = store.profiles().first()
        val activeId = store.activeId().first()
        return profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
    }

    suspend fun api(store: ProfileStore, http: OkHttpClient): AstrApi? =
        session(store, http)?.api

    /** 页面加载用：没有连接时抛 [AstrException.NoConnection]，异常文案直接可展示。 */
    suspend fun requireApi(store: ProfileStore, http: OkHttpClient): AstrApi =
        api(store, http) ?: throw AstrException.NoConnection()

    /** 失败（没有连接 / 地址非法）时返回 null；需要区分原因时用 [session]。 */
    suspend fun session(store: ProfileStore, http: OkHttpClient): AstrSession? {
        val profile = profile(store) ?: return null
        return runCatching { session(profile, http) }.getOrNull()
    }

    /** 地址非法时抛 [AstrException.InvalidBaseUrl]；调用方需要自己兜底。 */
    fun session(profile: Profile, http: OkHttpClient): AstrSession {
        val base = AstrBaseUrl.parse(profile.baseUrl)
        val client = PinnedTls.client(http, profile.certFingerprint)
        return AstrSession(
            profile = profile,
            api = AstrApi(AstrClient(base, credential(profile), client)),
            baseUrl = base,
            headers = authHeaders(profile),
            http = client,
        )
    }

    /** JWT 已经过期但还存着 API Key 时优先用 Key，否则整台机器会卡在 401 上。 */
    fun credential(profile: Profile): AstrCredential {
        val sessionUsable = profile.hasAdmin && !isSessionExpired(profile)
        return when {
            sessionUsable -> AstrCredential.Session(profile.jwt!!)
            profile.hasApiKey -> AstrCredential.ApiKey(profile.apiKey!!)
            profile.hasAdmin -> AstrCredential.Session(profile.jwt!!)
            else -> AstrCredential.None
        }
    }

    fun authHeaders(profile: Profile): Map<String, String> {
        val sessionUsable = profile.hasAdmin && !isSessionExpired(profile)
        return when {
            sessionUsable -> mapOf("Cookie" to "${AstrClient.JWT_COOKIE}=${profile.jwt}")
            profile.hasApiKey -> mapOf("X-API-Key" to profile.apiKey!!)
            profile.hasAdmin -> mapOf("Cookie" to "${AstrClient.JWT_COOKIE}=${profile.jwt}")
            else -> emptyMap()
        }
    }

    private fun isSessionExpired(profile: Profile): Boolean {
        val expiresAt = profile.jwtExpiresAt ?: return false
        return expiresAt < System.currentTimeMillis()
    }
}
