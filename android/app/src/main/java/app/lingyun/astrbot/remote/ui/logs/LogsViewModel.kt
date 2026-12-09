package app.lingyun.astrbot.remote.ui.logs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.LogEntry
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.net.SseClient
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * 日志页：先拉一次历史（服务端环形缓存），再可选地接 `/logs/live` 的 SSE。
 * live 帧本身带 `id:`，断线重连的补发交给服务端，客户端只保留最近 400 行。
 */
@HiltViewModel
class LogsViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val entries: List<LogEntry> = emptyList(),
        val loading: Boolean = true,
        val live: Boolean = false,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private var liveJob: Job? = null

    /** 实时日志可能一秒几十行；先攒着，最多每 250ms 合并进一次 state。 */
    private val pending = mutableListOf<LogEntry>()
    private var lastFlush = 0L

    fun refresh() {
        viewModelScope.launch {
            pending.clear()
            _state.update { it.copy(loading = true, error = null) }
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.logHistory() }
            val logs = result.getOrNull()
            if (logs == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取日志失败")
                }
                return@launch
            }
            _state.update {
                it.copy(entries = logs.takeLast(MAX_LINES), loading = false, error = null)
            }
        }
    }

    fun toggleLive() {
        if (_state.value.live) stopLive() else startLive()
    }

    fun stopLive() {
        liveJob?.cancel()
        liveJob = null
        flushPending()
        _state.update { it.copy(live = false) }
    }

    private fun flushPending() {
        if (pending.isEmpty()) return
        val batch = pending.toList()
        pending.clear()
        _state.update { it.copy(entries = (it.entries + batch).takeLast(MAX_LINES)) }
    }

    private fun startLive() {
        _state.update { it.copy(live = true, error = null) }
        liveJob = viewModelScope.launch {
            val profile = ActiveConnection.profile(store)
            if (profile == null) {
                _state.update { it.copy(live = false, error = "还没有可用的连接") }
                return@launch
            }
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull()
            val url = base?.resolve("api/v1/logs/live")?.toString()
            if (url == null) {
                _state.update { it.copy(live = false, error = "连接地址无效") }
                return@launch
            }
            val sse = SseClient(PinnedTls.client(http, profile.certFingerprint))
            runCatching {
                try {
                    sse.get(url, ActiveConnection.authHeaders(profile)).collect { payload ->
                        val entry = runCatching {
                            AstrClient.json.decodeFromString(LogEntry.serializer(), payload)
                        }.getOrNull() ?: return@collect
                        pending += entry
                        val now = System.currentTimeMillis()
                        if (now - lastFlush >= FLUSH_MS) {
                            lastFlush = now
                            flushPending()
                        }
                    }
                } finally {
                    flushPending()
                }
            }.onFailure { error ->
                _state.update { it.copy(live = false, error = error.message ?: "实时日志断开") }
            }
        }
    }

    override fun onCleared() {
        liveJob?.cancel()
    }

    private companion object {
        const val MAX_LINES = 400
        const val FLUSH_MS = 250L
    }
}
