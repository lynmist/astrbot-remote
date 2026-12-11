package app.lingyun.astrbot.remote.ui.plugins

import androidx.lifecycle.viewModelScope
import app.lingyun.astrbot.remote.core.api.PluginSource
import app.lingyun.astrbot.remote.core.net.AstrException
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.ui.common.ConnectionAwareViewModel
import app.lingyun.astrbot.remote.ui.common.apiCall
import app.lingyun.astrbot.remote.ui.common.displayMessage
import app.lingyun.astrbot.remote.ui.common.isPermissionDenied
import app.lingyun.astrbot.remote.ui.common.launchApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class PluginSourcesViewModel @Inject constructor(
    store: ProfileStore,
    http: OkHttpClient,
) : ConnectionAwareViewModel(store, http) {

    data class UiState(
        val rows: List<PluginSource> = emptyList(),
        val defaultRegistryUrl: String? = null,
        val loading: Boolean = true,
        val locked: Boolean = false,
        val error: String? = null,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() {
        viewModelScope.launch {
            val loaded = apiCall { requireApi().pluginSources() }
            _state.update { current ->
                loaded.fold(
                    onSuccess = { payload ->
                        current.copy(
                            rows = payload.sources,
                            defaultRegistryUrl = payload.defaultRegistryUrl,
                            loading = false,
                            locked = false,
                            error = null,
                        )
                    },
                    onFailure = { failure ->
                        current.copy(
                            loading = false,
                            locked = failure.isPermissionDenied(),
                            error = if (failure is AstrException.Forbidden) null else failure.displayMessage("读取失败"),
                        )
                    },
                )
            }
        }
    }

    fun add(url: String, name: String) {
        if (url.isBlank()) return
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(message = failure.displayMessage("添加失败")) }
            },
        ) {
            requireApi().addPluginSource(url.trim(), name.trim().takeIf { it.isNotEmpty() })
            _state.update { it.copy(message = "已添加") }
            refresh()
        }
    }

    fun remove(source: PluginSource) {
        viewModelScope.launchApi(
            onError = { failure ->
                _state.update { it.copy(message = failure.displayMessage("删除失败")) }
            },
        ) {
            requireApi().deletePluginSource(source.id.ifBlank { source.url })
            _state.update { it.copy(message = "已删除") }
            refresh()
        }
    }
}
