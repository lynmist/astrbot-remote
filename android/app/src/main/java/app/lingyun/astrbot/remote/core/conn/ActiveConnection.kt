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
import okhttp3.OkHttpClient

/** 当前连接 → 可直接用的 [AstrApi]。每个页面都用它，避免各自拼装凭据。 */
object ActiveConnection {

    suspend fun profile(store: ProfileStore): Profile? {
        val profiles = store.profiles().first()
        val activeId = store.activeId().first()
        return profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
    }

    suspend fun api(store: ProfileStore, http: OkHttpClient): AstrApi? {
        val profile = profile(store) ?: return null
        return try {
            AstrApi(
                AstrClient(
                    baseUrl = AstrBaseUrl.parse(profile.baseUrl),
                    credential = credential(profile),
                    http = PinnedTls.client(http, profile.certFingerprint),
                ),
            )
        } catch (e: AstrException) {
            null
        }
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
