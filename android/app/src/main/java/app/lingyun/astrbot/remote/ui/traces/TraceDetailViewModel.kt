package app.lingyun.astrbot.remote.ui.traces

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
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
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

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
            val detail = apiCall { requireApi().traceDetail(traceId) }.getOrElse { failure ->
                _state.update { it.copy(loading = false, error = failure.displayMessage("读取失败")) }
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
