package app.lingyun.astrbot.remote.ui.deck

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.SystemStats
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.isPermissionDenied
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class DeckViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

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
            val profile = ActiveConnection.profile(store)
            if (profile == null) {
                _state.value = UiState(error = "还没有连接")
                return@launch
            }

            _state.update { it.copy(profileName = profile.name, loading = true) }

            val session = apiCall { ActiveConnection.session(profile, http) }.getOrElse {
                _state.update { it.copy(loading = false, error = "地址无效") }
                return@launch
            }
            val api = session.api

            val started = System.nanoTime()
            val startTime = apiCall { api.startTime() }.getOrNull()
            val rtt = if (startTime != null) (System.nanoTime() - started) / 1_000_000 else null

            // 版本号很少变，一分钟拉一次就够了，不必每轮都问。
            val now = System.currentTimeMillis()
            val version = if (now - lastVersionAt > VERSION_INTERVAL_MS) {
                lastVersionAt = now
                apiCall { api.version().version }.getOrNull()
            } else {
                _state.value.version
            }

            val statsResult = apiCall { api.stats() }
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
                    locked = failure?.isPermissionDenied() ?: false,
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
