package app.lingyun.astrbot.remote.ui.traces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.JsonTree
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * 调用链列表：摘要字段由 trace 写入方决定（没有强 schema），这里按常见键兜底解析。
 * 详情点开单独一页，避免把大段 JSON 塞进列表。
 */
@HiltViewModel
class TracesViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class TraceRow(
        val id: String,
        val name: String,
        val state: String,
        val errors: Boolean,
        val models: Boolean,
        val plugins: Boolean,
        val startedAt: Long?,
    ) {
        val title: String get() = name.ifBlank { id.take(8) }
    }

    data class UiState(
        val rows: List<TraceRow> = emptyList(),
        val total: Int = 0,
        val loading: Boolean = true,
        val error: String? = null,
        val query: String = "",
        val errorsOnly: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun setQuery(value: String) = _state.update { it.copy(query = value) }

    fun setErrorsOnly(value: Boolean) {
        _state.update { it.copy(errorsOnly = value) }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            _state.update { it.copy(loading = true, error = null) }
            val current = _state.value
            val result = runCatching { api.traces(current.query, current.errorsOnly) }
            val payload = result.getOrNull()
            if (payload == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取调用链失败")
                }
                return@launch
            }
            _state.update {
                it.copy(
                    rows = payload.traces.map(::parseRow),
                    total = payload.total,
                    loading = false,
                    error = null,
                )
            }
        }
    }

    private fun parseRow(raw: JsonObject): TraceRow {
        val id = stringOf(raw, "trace_id")
        val name = listOf("name", "root_name", "display_name", "span_name", "operation")
            .map { stringOf(raw, it) }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val state = stringOf(raw, "state").ifBlank { "unknown" }
        val startNanos = number(raw, "start_time_unix_nano")
            ?: number(raw, "start_ns")
        return TraceRow(
            id = id,
            name = name,
            state = state,
            errors = JsonTree.booleanOf(raw["has_errors"]),
            models = JsonTree.booleanOf(raw["has_models"]),
            plugins = JsonTree.booleanOf(raw["has_plugins"]),
            startedAt = startNanos?.let { it / 1_000_000_000 },
        )
    }

    private fun stringOf(obj: JsonObject, key: String): String = JsonTree.stringOf(obj[key])

    private fun number(obj: JsonObject, key: String): Long? =
        (obj[key] as? JsonPrimitive)?.content?.toLongOrNull()

    companion object {
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")
    }
}

internal fun formatTraceTime(epochSeconds: Long?): String {
    if (epochSeconds == null || epochSeconds <= 0) return "--"
    return runCatching {
        Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()).format(TracesViewModel.TIME_FORMAT)
    }.getOrDefault("--")
}
