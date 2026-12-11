package app.lingyun.astrbot.remote.ui.logs

import android.content.Context
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.LogEntry
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.net.FileDownloader
import app.lingyun.astrbot.remote.core.net.PinnedTls
import app.lingyun.astrbot.remote.core.net.SseClient
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import app.lingyun.astrbot.remote.ui.common.launchApi
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * 日志页：先拉一次历史（服务端环形缓存），再可选地接 `/logs/live` 的 SSE。
 * live 帧本身带 `id:`，断线重连的补发交给服务端，客户端只保留最近 400 行。
 */
@HiltViewModel
class LogsViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
    @ApplicationContext private val context: Context,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val entries: List<LogEntry> = emptyList(),
        val loading: Boolean = true,
        val live: Boolean = false,
        val error: String? = null,
        val exporting: Boolean = false,
        val saved: File? = null,
        val traceEnabled: Boolean? = null,
        val traceBusy: Boolean = false,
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
            val loaded = apiCall { requireApi().logHistory() }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { logs ->
                        current.copy(entries = logs.takeLast(MAX_LINES), loading = false, error = null)
                    },
                    onFailure = { failure ->
                        current.copy(loading = false, error = failure.displayMessage("读取日志失败"))
                    },
                )
            }
        }
    }

    fun toggleLive() {
        if (_state.value.live) stopLive() else startLive()
    }

    /** 导出走 `GET /logs/export`，返回 ZIP；保存到 cache 后由界面分享。 */
    fun exportLogs() {
        if (_state.value.exporting) return
        _state.update { it.copy(exporting = true, error = null) }
        viewModelScope.launch {
            val profile = ActiveConnection.profile(store)
            if (profile == null || profile.jwt.isNullOrBlank()) {
                _state.update { it.copy(exporting = false, error = "导出日志需要管理员会话") }
                return@launch
            }
            val base = runCatching { AstrBaseUrl.parse(profile.baseUrl) }.getOrNull()
            if (base == null) {
                _state.update { it.copy(exporting = false, error = "连接地址无效") }
                return@launch
            }
            val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
            runCatching {
                FileDownloader(PinnedTls.client(http, profile.certFingerprint))
                    .downloadGet(
                        base = base,
                        headers = ActiveConnection.authHeaders(profile),
                        path = "api/v1/logs/export?redact=true",
                        directory = File(context.cacheDir, "exports"),
                        filename = "astrbot-logs-$stamp.zip",
                    )
            }.onSuccess { file ->
                _state.update { it.copy(exporting = false, saved = file) }
            }.onFailure { error ->
                _state.update { it.copy(exporting = false, error = error.message ?: "导出失败") }
            }
        }
    }

    fun dismissSaved() = _state.update { it.copy(saved = null) }

    fun refreshTraceSettings() {
        viewModelScope.launch {
            val api = apiCall { requireApi() }.getOrElse { failure ->
                _state.update { it.copy(error = failure.displayMessage("读取失败")) }
                return@launch
            }
            val enabled = apiCall { api.traceSettings() }.getOrNull() ?: return@launch
            _state.update { it.copy(traceEnabled = enabled) }
        }
    }

    fun toggleTrace() {
        val current = _state.value.traceEnabled ?: return
        if (_state.value.traceBusy) return
        val target = !current
        _state.update { it.copy(traceBusy = true) }
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(traceBusy = false, error = failure.displayMessage("切换失败")) }
            },
        ) {
            requireApi().setTraceEnabled(target)
            _state.update { it.copy(traceBusy = false, traceEnabled = target) }
        }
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
            } catch (cancel: CancellationException) {
                // 「停止实时」/ 离开页面会取消这个 job：不是错误，别写成红字。
                throw cancel
            } catch (error: Exception) {
                _state.update { it.copy(live = false, error = error.message ?: "实时日志断开") }
            } finally {
                flushPending()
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
