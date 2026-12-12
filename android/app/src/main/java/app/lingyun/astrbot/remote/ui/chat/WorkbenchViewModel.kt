package app.lingyun.astrbot.remote.ui.chat

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.WorkbenchView
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/** 工作台 launcher：`GET /chat/workbench/views` 列出启用的独立视图。 */
@HiltViewModel
class WorkbenchViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val loading: Boolean = true,
        val views: List<WorkbenchView> = emptyList(),
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val loaded = apiCall { requireApi().workbenchViews() }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { views -> current.copy(loading = false, views = views, error = null) },
                    onFailure = { failure -> current.copy(loading = false, error = failure.displayMessage("读取工作台失败")) },
                )
            }
        }
    }
}
