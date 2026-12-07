package app.lingyun.astrbot.remote.ui.connections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.auth.AuthApi
import app.lingyun.astrbot.remote.core.conn.ConnectionProbe
import app.lingyun.astrbot.remote.core.conn.ProbeResult
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.Profile
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class ConnectionsViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class Row(val profile: Profile, val probe: ProbeResult? = null)

    data class UiState(
        val rows: List<Row> = emptyList(),
        val activeId: String? = null,
        val busy: Boolean = false,
        val message: String? = null,
    )

    private val probes = MutableStateFlow<Map<String, ProbeResult>>(emptyMap())
    private val busy = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<UiState> = combine(
        store.profiles(),
        store.activeId(),
        probes,
        busy,
        message,
    ) { profiles, activeId, probeMap, isBusy, text ->
        UiState(
            rows = profiles.map { Row(it, probeMap[it.id]) },
            activeId = activeId,
            busy = isBusy,
            message = text,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    /** 并行探测所有连接，4s 一轮由页面驱动。 */
    fun refresh() {
        viewModelScope.launch {
            val profiles = store.profiles().first()
            if (profiles.isEmpty()) {
                probes.value = emptyMap()
                return@launch
            }
            busy.value = true
            val results = coroutineScope {
                profiles.map { profile -> async { profile.id to probe(profile) } }.awaitAll()
            }
            probes.value = results.toMap()
            busy.value = false
        }
    }

    fun activate(id: String) {
        viewModelScope.launch { store.setActive(id) }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            store.delete(id)
            probes.update { it - id }
        }
    }

    fun save(profile: Profile) {
        viewModelScope.launch {
            store.upsert(profile)
            if (store.activeId().first() == null) store.setActive(profile.id)
            message.value = "已保存"
            refresh()
        }
    }

    fun login(profile: Profile, username: String, password: String, code: String?) {
        viewModelScope.launch {
            busy.value = true
            message.value = null
            try {
                val client = AstrClient(
                    baseUrl = AstrBaseUrl.parse(profile.baseUrl),
                    credential = AstrCredential.None,
                    http = http,
                )
                val session = AuthApi(client).login(
                    username = username.trim(),
                    password = password,
                    code = code?.trim()?.takeIf { it.isNotEmpty() },
                )
                store.upsert(
                    profile.copy(
                        adminUsername = username.trim(),
                        adminPassword = password,
                        jwt = session.token,
                        jwtExpiresAt = System.currentTimeMillis() + JWT_TTL_MS,
                    ),
                )
                message.value = "管理员会话已建立"
                refresh()
            } catch (e: AstrException) {
                message.value = e.message ?: "登录失败"
            } finally {
                busy.value = false
            }
        }
    }

    fun clearMessage() {
        message.value = null
    }

    private suspend fun probe(profile: Profile): ProbeResult {
        val first = runProbe(profile)
        if (!shouldRenew(profile, first)) return first
        val renewed = runCatching { renewSession(profile) }.getOrNull() ?: return first
        return runProbe(renewed)
    }

    /** Key 被吊销或 JWT 过期时，只要存过管理员密码就静默重登一次。 */
    private fun shouldRenew(profile: Profile, result: ProbeResult): Boolean =
        result.reachable && !result.authorized &&
            !profile.adminUsername.isNullOrBlank() &&
            !profile.adminPassword.isNullOrBlank()

    private suspend fun renewSession(profile: Profile): Profile {
        val client = AstrClient(
            baseUrl = AstrBaseUrl.parse(profile.baseUrl),
            credential = AstrCredential.None,
            http = http,
        )
        val session = AuthApi(client).login(
            username = profile.adminUsername!!,
            password = profile.adminPassword!!,
        )
        val renewed = profile.copy(
            jwt = session.token,
            jwtExpiresAt = System.currentTimeMillis() + JWT_TTL_MS,
        )
        store.upsert(renewed)
        return renewed
    }

    private suspend fun runProbe(profile: Profile): ProbeResult = try {
        val credential = when {
            profile.hasAdmin -> AstrCredential.Session(profile.jwt!!)
            profile.hasApiKey -> AstrCredential.ApiKey(profile.apiKey!!)
            else -> AstrCredential.None
        }
        val client = AstrClient(
            baseUrl = AstrBaseUrl.parse(profile.baseUrl),
            credential = credential,
            http = http,
        )
        ConnectionProbe.run(AstrApi(client))
    } catch (e: AstrException) {
        ProbeResult()
    }

    private companion object {
        const val JWT_TTL_MS = 7L * 24 * 60 * 60 * 1000
    }
}
