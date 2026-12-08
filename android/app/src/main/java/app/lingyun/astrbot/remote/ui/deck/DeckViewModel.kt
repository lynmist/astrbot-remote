package app.lingyun.astrbot.remote.ui.deck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrApi
import app.lingyun.astrbot.remote.core.api.SystemStats
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.AstrCredential
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class DeckViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val profileName: String? = null,
        val version: String? = null,
        val stats: SystemStats? = null,
        val uptimeSeconds: Long? = null,
        val latency: List<Long> = emptyList(),
        val locked: Boolean = false,
        val error: String? = null,
        val loading: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private var round = 0
    private var lastVersionAt = 0L

    fun refresh() {
        viewModelScope.launch {
            val current = ++round
            val profiles = store.profiles().first()
            val activeId = store.activeId().first()
            val profile = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
            if (profile == null) {
                _state.value = UiState(error = "还没有连接")
                return@launch
            }

            _state.update { it.copy(profileName = profile.name, loading = true) }

            val credential = when {
                profile.hasAdmin -> AstrCredential.Session(profile.jwt!!)
                profile.hasApiKey -> AstrCredential.ApiKey(profile.apiKey!!)
                else -> AstrCredential.None
            }

            val api = try {
                AstrApi(
                    AstrClient(
                        AstrBaseUrl.parse(profile.baseUrl),
                        credential,
                        PinnedTls.client(http, profile.certFingerprint),
                    ),
                )
            } catch (e: AstrException) {
                _state.update { it.copy(loading = false, error = "地址无效") }
                return@launch
            }

            val started = System.nanoTime()
            val startTime = runCatching { api.startTime() }.getOrNull()
            val rtt = if (startTime != null) (System.nanoTime() - started) / 1_000_000 else null

            // 版本号很少变，一分钟拉一次就够了，不必每轮都问。
            val now = System.currentTimeMillis()
            val version = if (now - lastVersionAt > VERSION_INTERVAL_MS) {
                lastVersionAt = now
                runCatching { api.version().version }.getOrNull()
            } else {
                _state.value.version
            }

            val statsResult = runCatching { api.stats() }
            val stats = statsResult.getOrNull()
            val failure = statsResult.exceptionOrNull()
            val nowSeconds = now / 1000
            val bootedAt = stats?.startTime?.takeIf { it > 0 } ?: startTime?.takeIf { it > 0 }

            // 慢网下会有多轮并发，只让最后一轮落地，避免旧结果把新状态盖回去。
            if (current != round) return@launch

            _state.update { old ->
                old.copy(
                    loading = false,
                    version = version,
                    stats = stats,
                    locked = failure is AstrException.Forbidden || failure is AstrException.Unauthorized,
                    error = if (startTime == null) "连不上服务器" else null,
                    uptimeSeconds = bootedAt?.let { nowSeconds - it },
                    latency = (old.latency + listOfNotNull(rtt)).takeLast(SAMPLES),
                )
            }
        }
    }

    private companion object {
        const val SAMPLES = 24
        const val VERSION_INTERVAL_MS = 60_000L
    }
}
