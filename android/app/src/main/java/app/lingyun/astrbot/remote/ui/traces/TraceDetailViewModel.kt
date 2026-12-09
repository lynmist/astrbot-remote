package app.lingyun.astrbot.remote.ui.traces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.AstrClient
import app.lingyun.astrbot.remote.core.conn.ActiveConnection
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class TraceDetailViewModel @Inject constructor(
    private val store: ProfileStore,
    private val http: OkHttpClient,
) : ViewModel() {

    data class UiState(
        val id: String = "",
        val text: String = "",
        val loading: Boolean = true,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load(traceId: String) {
        _state.update { it.copy(id = traceId, loading = true, error = null) }
        viewModelScope.launch {
            val api = ActiveConnection.api(store, http)
            if (api == null) {
                _state.update { it.copy(loading = false, error = "还没有可用的连接") }
                return@launch
            }
            val result = runCatching { api.traceDetail(traceId) }
            val detail = result.getOrNull()
            if (detail == null) {
                _state.update {
                    it.copy(loading = false, error = result.exceptionOrNull()?.message ?: "读取失败")
                }
                return@launch
            }
            val text = runCatching { PRETTY.encodeToString(JsonObject.serializer(), detail) }
                .getOrElse { "{}" }
            _state.update { it.copy(text = text, loading = false, error = null) }
        }
    }

    private companion object {
        val PRETTY = Json { prettyPrint = true }
    }
}
