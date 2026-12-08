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

    fun credential(profile: Profile): AstrCredential = when {
        profile.hasAdmin -> AstrCredential.Session(profile.jwt!!)
        profile.hasApiKey -> AstrCredential.ApiKey(profile.apiKey!!)
        else -> AstrCredential.None
    }

    fun authHeaders(profile: Profile): Map<String, String> = when {
        profile.hasAdmin -> mapOf("Cookie" to "${AstrClient.JWT_COOKIE}=${profile.jwt}")
        profile.hasApiKey -> mapOf("X-API-Key" to profile.apiKey!!)
        else -> emptyMap()
    }
}
